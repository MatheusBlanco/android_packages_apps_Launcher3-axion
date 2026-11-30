/*
 * Copyright (C) 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.launcher3.shortcuts;

import static com.android.launcher3.util.Executors.MAIN_EXECUTOR;
import static com.android.launcher3.util.Executors.MODEL_EXECUTOR;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.ShortcutInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.Drawable;
import android.os.UserHandle;
import android.text.TextUtils;
import android.util.LruCache;
import android.util.Pair;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.android.launcher3.LauncherAppState;
import com.android.launcher3.LauncherSettings;
import com.android.launcher3.SuperIconGlyphRenderer;
import com.android.launcher3.Utilities;
import com.android.launcher3.icons.BitmapInfo;
import com.android.launcher3.icons.IconCache;
import com.android.launcher3.model.data.ItemInfo;
import com.android.launcher3.model.data.WorkspaceItemInfo;
import com.android.launcher3.popup.PopupPopulator;
import com.android.launcher3.util.ApplicationInfoWrapper;
import com.android.launcher3.util.ComponentKey;
import com.android.launcher3.views.ActivityContext;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** Discovers, filters, and caches deep shortcuts for expanded home screen icons. */
public final class SuperIconShortcutHelper {

    private static final int MAX_CACHE_SIZE = 50;
    private static final String ID_SEPARATOR = "\u001F";
    private static final LruCache<ComponentKey, List<WorkspaceItemInfo>> sCache =
            new LruCache<>(MAX_CACHE_SIZE);
    private static final Map<WorkspaceItemInfo, Bitmap[]> sGlyphCache =
            Collections.synchronizedMap(new WeakHashMap<WorkspaceItemInfo, Bitmap[]>());

    private SuperIconShortcutHelper() { }

    public interface Callback {
        void onShortcutsLoaded(@NonNull List<WorkspaceItemInfo> shortcuts);
    }

    public static boolean isSupportedSpan(int spanX, int spanY) {
        return (spanX == 1 && spanY == 1)
                || (spanX == 2 && spanY == 1)
                || (spanX == 1 && spanY == 2)
                || (spanX == 2 && spanY == 2);
    }

    public static int getMaxShortcutCount(@Nullable ItemInfo info) {
        if (info == null) return 0;
        if (info.spanX == 2 && info.spanY == 2) return 3;
        if ((info.spanX == 2 && info.spanY == 1) || (info.spanX == 1 && info.spanY == 2)) {
            return 2;
        }
        return 0;
    }

    @NonNull
    public static List<String> getSelectedShortcutIds(@Nullable ItemInfo info) {
        if (!(info instanceof WorkspaceItemInfo workspaceInfo)
                || TextUtils.isEmpty(workspaceInfo.superIconShortcuts)) {
            return Collections.emptyList();
        }
        String[] ids = TextUtils.split(workspaceInfo.superIconShortcuts, ID_SEPARATOR);
        List<String> result = new ArrayList<>(ids.length);
        Collections.addAll(result, ids);
        return result;
    }

    public static void setSelectedShortcutIds(
            @NonNull WorkspaceItemInfo info, @NonNull List<String> shortcutIds) {
        info.superIconShortcuts = shortcutIds.isEmpty()
                ? null
                : TextUtils.join(ID_SEPARATOR, shortcutIds);
    }

    @Nullable
    public static String getShortcutId(@Nullable WorkspaceItemInfo shortcut) {
        if (shortcut == null || shortcut.itemType != LauncherSettings.Favorites.ITEM_TYPE_DEEP_SHORTCUT) {
            return null;
        }
        try {
            return ShortcutKey.fromItemInfo(shortcut).getId();
        } catch (RuntimeException e) {
            return null;
        }
    }

    @Nullable
    public static List<WorkspaceItemInfo> getCachedShortcuts(@Nullable ItemInfo appInfo) {
        if (appInfo == null) return null;
        ComponentKey key = appInfo.getComponentKey();
        if (key == null) return null;
        synchronized (sCache) {
            return sCache.get(key);
        }
    }

    /** Returns the selected shortcuts in their saved order, dropping shortcuts that no longer exist. */
    @NonNull
    public static List<WorkspaceItemInfo> resolveSelectedShortcuts(
            @Nullable ItemInfo appInfo, @Nullable List<WorkspaceItemInfo> available) {
        List<String> selectedIds = getSelectedShortcutIds(appInfo);
        if (selectedIds.isEmpty() || available == null || available.isEmpty()) {
            return Collections.emptyList();
        }

        LinkedHashMap<String, WorkspaceItemInfo> byId = new LinkedHashMap<>();
        for (WorkspaceItemInfo shortcut : available) {
            String id = getShortcutId(shortcut);
            if (id != null) {
                byId.put(id, shortcut);
            }
        }

        List<WorkspaceItemInfo> result = new ArrayList<>();
        for (String id : selectedIds) {
            WorkspaceItemInfo shortcut = byId.get(id);
            if (shortcut != null && !result.contains(shortcut)) {
                result.add(shortcut);
            }
        }
        return result;
    }

    /** Asynchronously loads all published shortcuts for the app. */
    public static void loadShortcutsForApp(@NonNull Context context, @NonNull ItemInfo appInfo,
            @NonNull Callback callback) {
        ComponentKey key = appInfo.getComponentKey();
        if (key == null) {
            callback.onShortcutsLoaded(Collections.emptyList());
            return;
        }
        synchronized (sCache) {
            List<WorkspaceItemInfo> cached = sCache.get(key);
            if (cached != null) {
                callback.onShortcutsLoaded(cached);
                return;
            }
        }

        ComponentName activity = appInfo.getTargetComponent();
        UserHandle user = appInfo.user;
        String targetPackage = appInfo.getTargetPackage();
        if (targetPackage == null) {
            callback.onShortcutsLoaded(Collections.emptyList());
            return;
        }

        Context appContext = context.getApplicationContext();
        MODEL_EXECUTOR.getHandler().postAtFrontOfQueue(() -> {
            List<ShortcutInfo> shortcuts = Collections.emptyList();
            try {
                if (activity != null) {
                    shortcuts = new ShortcutRequest(appContext, user)
                            .withContainer(activity).query(ShortcutRequest.PUBLISHED);
                }
                if (shortcuts.size() < 2) {
                    List<ShortcutInfo> packageShortcuts = new ShortcutRequest(appContext, user)
                            .forPackage(targetPackage).query(ShortcutRequest.PUBLISHED);
                    if (packageShortcuts != null && !packageShortcuts.isEmpty()) {
                        shortcuts = packageShortcuts;
                    }
                }
                shortcuts = PopupPopulator.sortAndFilterShortcuts(shortcuts);
            } catch (Exception ignored) {
                // Shortcut providers can disappear while the launcher is loading.
            }

            List<WorkspaceItemInfo> result = new ArrayList<>();
            if (shortcuts != null && !shortcuts.isEmpty()) {
                ApplicationInfoWrapper infoWrapper =
                        new ApplicationInfoWrapper(appContext, targetPackage, user);
                IconCache cache = LauncherAppState.getInstance(appContext).getIconCache();
                for (int i = 0; i < shortcuts.size(); i++) {
                    ShortcutInfo shortcut = shortcuts.get(i);
                    WorkspaceItemInfo item = new WorkspaceItemInfo(shortcut, appContext);
                    item.rank = i;
                    item.container = LauncherSettings.Favorites.CONTAINER_SHORTCUTS;
                    cache.getShortcutIcon(item, shortcut, infoWrapper);
                    Bitmap normalGlyph = SuperIconGlyphRenderer.createShortcutGlyph(
                            context, item, false, 128);
                    Bitmap themedGlyph = SuperIconGlyphRenderer.createShortcutGlyph(
                            context, item, true, 128);
                    Bitmap themedIcon = null;
                    try {
                        themedIcon = renderDrawable(
                                item.newIcon(context, BitmapInfo.FLAG_THEMED), 128);
                    } catch (Exception ignored) {
                        // Fall through to the adaptive themed icon below.
                    }
                    if (themedIcon == null) {
                        try {
                            Pair<AdaptiveIconDrawable, Drawable> full = Utilities.getFullDrawable(
                                    ActivityContext.lookupContext(context), item,
                                    128, 128, true);
                            if (full != null) {
                                themedIcon = SuperIconGlyphRenderer.renderFullIcon(
                                        full.first, 128);
                            }
                        } catch (Exception ignored) {
                            // Themed icons may not be available for every shortcut.
                        }
                    }
                    sGlyphCache.put(item, new Bitmap[]{
                            normalGlyph, themedGlyph, themedIcon});
                    result.add(item);
                }
            }

            List<WorkspaceItemInfo> immutableResult =
                    Collections.unmodifiableList(new ArrayList<>(result));
            synchronized (sCache) {
                sCache.put(key, immutableResult);
            }
            MAIN_EXECUTOR.execute(() -> callback.onShortcutsLoaded(immutableResult));
        });
    }

    @Nullable
    private static Bitmap renderDrawable(@Nullable Drawable drawable, int size) {
        if (drawable == null || size <= 0) return null;
        try {
            Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bitmap);
            drawable.setBounds(0, 0, size, size);
            drawable.draw(canvas);
            return bitmap;
        } catch (Exception e) {
            return null;
        }
    }

    @Nullable
    public static Bitmap getShortcutGlyph(
            @Nullable WorkspaceItemInfo shortcut, boolean themed) {
        if (shortcut == null) return null;
        Bitmap[] glyphs = sGlyphCache.get(shortcut);
        if (glyphs == null) return null;
        Bitmap glyph = glyphs[themed ? 1 : 0];
        return glyph != null ? glyph : glyphs[1];
    }

    @Nullable
    public static Bitmap getShortcutThemedIcon(@Nullable WorkspaceItemInfo shortcut) {
        if (shortcut == null) return null;
        Bitmap[] glyphs = sGlyphCache.get(shortcut);
        return glyphs == null || glyphs.length < 3 ? null : glyphs[2];
    }

    /** Clears cached shortcuts after package or shortcut changes. */
    public static void clearCache() {
        synchronized (sCache) {
            sCache.evictAll();
        }
        sGlyphCache.clear();
    }
}
