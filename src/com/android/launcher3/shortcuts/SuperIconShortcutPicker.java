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

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.android.launcher3.BubbleTextView;
import com.android.launcher3.Launcher;
import com.android.launcher3.LauncherSettings;
import com.android.launcher3.R;
import com.android.launcher3.model.data.WorkspaceItemInfo;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Lets the user choose which deep shortcuts are shown inside an expanded home screen icon. */
public final class SuperIconShortcutPicker {

    @Nullable
    private static WeakReference<AlertDialog> sOpenDialog = new WeakReference<>(null);

    private SuperIconShortcutPicker() { }

    /**
     * Shows the shortcut picker for the supplied icon.
     *
     * @param showEmptyMessage whether to show a message when the app has no published shortcuts.
     *                         Auto-opening after a resize uses {@code false} to avoid interrupting
     *                         the user when there is nothing to choose.
     */
    public static void show(
            @NonNull Launcher launcher,
            @NonNull BubbleTextView icon,
            boolean showEmptyMessage) {
        if (!(icon.getTag() instanceof WorkspaceItemInfo item)
                || item.container != LauncherSettings.Favorites.CONTAINER_DESKTOP) {
            return;
        }
        int maxShortcuts = SuperIconShortcutHelper.getMaxShortcutCount(item);
        if (maxShortcuts <= 0) return;

        dismissOpenDialog();
        SuperIconShortcutHelper.loadShortcutsForApp(launcher, item, shortcuts -> {
            if (launcher.isDestroyed() || !icon.isAttachedToWindow() || icon.getTag() != item) {
                return;
            }
            if (shortcuts.isEmpty()) {
                if (showEmptyMessage) {
                    Toast.makeText(launcher, R.string.super_icon_no_shortcuts,
                            Toast.LENGTH_SHORT).show();
                }
                return;
            }
            showPicker(launcher, icon, item, shortcuts, maxShortcuts);
        });
    }

    private static void showPicker(
            Launcher launcher,
            BubbleTextView icon,
            WorkspaceItemInfo item,
            List<WorkspaceItemInfo> shortcuts,
            int maxShortcuts) {
        Context context = launcher;
        float density = context.getResources().getDisplayMetrics().density;
        int padding = Math.round(20 * density);
        int rowMinHeight = Math.round(56 * density);
        int iconSize = Math.round(40 * density);
        int iconEndPadding = Math.round(16 * density);

        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(padding, Math.round(8 * density), padding, Math.round(8 * density));

        TextView hint = new TextView(context);
        hint.setText(context.getString(R.string.super_icon_choose_shortcuts_hint, maxShortcuts));
        hint.setTextSize(14);
        hint.setAlpha(0.7f);
        hint.setPadding(0, 0, 0, Math.round(8 * density));
        content.addView(hint);

        Set<String> availableIds = new LinkedHashSet<>();
        for (WorkspaceItemInfo shortcut : shortcuts) {
            String id = SuperIconShortcutHelper.getShortcutId(shortcut);
            if (!TextUtils.isEmpty(id)) availableIds.add(id);
        }
        Set<String> selectedIds = new LinkedHashSet<>();
        for (String id : SuperIconShortcutHelper.getSelectedShortcutIds(item)) {
            if (selectedIds.size() >= maxShortcuts) break;
            if (availableIds.contains(id)) selectedIds.add(id);
        }
        List<RowHolder> rows = new ArrayList<>();

        for (WorkspaceItemInfo shortcut : shortcuts) {
            String shortcutId = SuperIconShortcutHelper.getShortcutId(shortcut);
            if (TextUtils.isEmpty(shortcutId)) continue;

            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(rowMinHeight);
            row.setPadding(0, 0, 0, 0);
            row.setClickable(true);
            row.setFocusable(true);

            ImageView iconView = new ImageView(context);
            LinearLayout.LayoutParams iconParams =
                    new LinearLayout.LayoutParams(iconSize, iconSize);
            iconParams.setMarginEnd(iconEndPadding);
            iconView.setLayoutParams(iconParams);
            if (shortcut.bitmap != null) {
                Drawable shortcutIcon = shortcut.newIcon(context);
                iconView.setImageDrawable(shortcutIcon);
            }
            row.addView(iconView);

            TextView label = new TextView(context);
            label.setText(shortcut.title);
            label.setTextSize(16);
            label.setSingleLine(true);
            label.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            label.setLayoutParams(labelParams);
            row.addView(label);

            CheckBox checkBox = new CheckBox(context);
            checkBox.setClickable(false);
            checkBox.setFocusable(false);
            checkBox.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            row.addView(checkBox);

            RowHolder holder = new RowHolder(shortcutId, row, checkBox);
            rows.add(holder);
            row.setOnClickListener(v -> {
                if (selectedIds.contains(shortcutId)) {
                    selectedIds.remove(shortcutId);
                } else if (selectedIds.size() < maxShortcuts) {
                    selectedIds.add(shortcutId);
                } else {
                    Toast.makeText(context,
                            context.getString(R.string.super_icon_shortcut_limit, maxShortcuts),
                            Toast.LENGTH_SHORT).show();
                }
                updateRows(rows, selectedIds);
            });
            content.addView(row);
        }

        updateRows(rows, selectedIds);

        ScrollView scrollView = new ScrollView(context);
        scrollView.addView(content);

        AlertDialog dialog = new AlertDialog.Builder(context)
                .setTitle(R.string.super_icon_choose_shortcuts)
                .setView(scrollView)
                .setPositiveButton(R.string.super_icon_save, (d, which) -> {
                    List<String> ids = new ArrayList<>(selectedIds);
                    SuperIconShortcutHelper.setSelectedShortcutIds(item, ids);
                    List<WorkspaceItemInfo> selected = SuperIconShortcutHelper
                            .resolveSelectedShortcuts(item, shortcuts);
                    icon.setSuperIconShortcuts(selected);
                    launcher.getModelWriter().updateItemInDatabase(item);
                })
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        sOpenDialog = new WeakReference<>(dialog);
        dialog.show();
    }

    private static void updateRows(List<RowHolder> rows, Set<String> selectedIds) {
        for (RowHolder row : rows) {
            boolean checked = selectedIds.contains(row.shortcutId);
            row.checkBox.setChecked(checked);
            row.row.setSelected(checked);
        }
    }

    private static void dismissOpenDialog() {
        AlertDialog dialog = sOpenDialog.get();
        if (dialog != null && dialog.isShowing()) {
            dialog.dismiss();
        }
        sOpenDialog = new WeakReference<>(null);
    }

    private static final class RowHolder {
        final String shortcutId;
        final View row;
        final CheckBox checkBox;

        RowHolder(String shortcutId, View row, CheckBox checkBox) {
            this.shortcutId = shortcutId;
            this.row = row;
            this.checkBox = checkBox;
        }
    }
}
