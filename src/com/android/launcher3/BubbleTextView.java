/*
 * Copyright (C) 2008 The Android Open Source Project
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

package com.android.launcher3;

import static android.graphics.fonts.FontStyle.FONT_WEIGHT_BOLD;
import static android.graphics.fonts.FontStyle.FONT_WEIGHT_NORMAL;
import static android.text.Layout.Alignment.ALIGN_NORMAL;

import static com.android.launcher3.BubbleTextView.RunningAppState.MINIMIZED;
import static com.android.launcher3.BubbleTextView.RunningAppState.RUNNING;
import static com.android.launcher3.Flags.enableContrastTiles;
import static com.android.launcher3.Flags.enableScalabilityForDesktopExperience;
import static com.android.launcher3.LauncherPrefsExt.ALLAPPS_THEMED_ICONS;
import static com.android.launcher3.LauncherPrefsExt.SHOW_DESKTOP_LABELS;
import static com.android.launcher3.LauncherPrefsExt.SHOW_DRAWER_LABELS;
import static com.android.launcher3.UtilitiesKt.drawWorkspaceItemSelectionHighlight;
import static com.android.launcher3.graphics.AutomatedIconDelegate.newAutomatedIcon;
import static com.android.launcher3.graphics.PreloadIconDelegate.extractPreloadDelegate;
import static com.android.launcher3.graphics.PreloadIconDelegate.hasPendingAnimationCompleted;
import static com.android.launcher3.graphics.PreloadIconDelegate.newPendingIcon;
import static com.android.launcher3.icons.BitmapInfo.FLAG_NO_BADGE;
import static com.android.launcher3.icons.BitmapInfo.FLAG_SKIP_USER_BADGE;
import static com.android.launcher3.icons.BitmapInfo.FLAG_THEMED;
import static com.android.launcher3.icons.GraphicsUtils.setColorAlphaBound;
import static com.android.launcher3.icons.IconNormalizer.ICON_VISIBLE_AREA_FACTOR;
import static com.android.launcher3.icons.cache.CacheLookupFlag.DEFAULT_LOOKUP_FLAG;
import static com.android.launcher3.model.data.ItemInfoWithIcon.FLAG_AUTOMATED;
import static com.android.launcher3.model.data.ItemInfoWithIcon.FLAG_INCREMENTAL_DOWNLOAD_ACTIVE;
import static com.android.launcher3.model.data.ItemInfoWithIcon.FLAG_INSTALL_SESSION_ACTIVE;
import static com.android.launcher3.model.data.ItemInfoWithIcon.FLAG_SHOW_DOWNLOAD_PROGRESS_MASK;
import static com.android.launcher3.util.MultiTranslateDelegate.INDEX_TASKBAR_APP_RUNNING_STATE_ANIM;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.TypedArray;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.icu.text.MessageFormat;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.TextUtils.TruncateAt;
import android.text.style.ImageSpan;
import android.util.AttributeSet;
import android.util.Log;
import android.util.Pair;
import android.util.Property;
import android.util.TypedValue;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.SoundEffectConstants;
import android.view.View;
import android.view.ViewDebug;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;
import android.widget.TextView;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.UiThread;
import androidx.annotation.VisibleForTesting;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;

import com.android.launcher3.accessibility.BaseAccessibilityDelegate;
import com.android.launcher3.anim.AnimatedFloat;
import com.android.launcher3.apppairs.AppPairIcon;
import com.android.launcher3.dot.DotInfo;
import com.android.launcher3.dragndrop.DragOptions.PreDragCondition;
import com.android.launcher3.dragndrop.DraggableView;
import com.android.launcher3.folder.FolderIcon;
import com.android.launcher3.graphics.AutomatedIconDelegate;
import com.android.launcher3.graphics.PreloadIconDelegate;
import com.android.launcher3.graphics.ThemeManager;
import com.android.launcher3.icons.BitmapInfo;
import com.android.launcher3.icons.BitmapInfo.DrawableCreationFlags;
import com.android.launcher3.icons.DotRenderer;
import com.android.launcher3.icons.DotRenderer.IconShapeInfo;
import com.android.launcher3.icons.FastBitmapDrawable;
import com.android.launcher3.icons.IconCache.ItemInfoUpdateReceiver;
import com.android.launcher3.icons.LauncherIcons;
import com.android.launcher3.icons.PlaceHolderDrawableDelegate;
import com.android.launcher3.icons.cache.CacheLookupFlag;
import com.android.launcher3.model.data.AppInfo;
import com.android.launcher3.model.data.ItemInfo;
import com.android.launcher3.model.data.ItemInfoWithIcon;
import com.android.launcher3.model.data.WorkspaceItemInfo;
import com.android.launcher3.popup.IconViewController;
import com.android.launcher3.popup.Poppable;
import com.android.launcher3.popup.PoppableType;
import com.android.launcher3.popup.Popup;
import com.android.launcher3.popup.PopupController;
import com.android.launcher3.search.StringMatcherUtility;
import com.android.launcher3.shortcuts.SuperIconShortcutHelper;
import com.android.launcher3.touch.ItemClickHandler;
import com.android.launcher3.touch.CustomActionsListener;
import com.android.launcher3.touch.CustomEventsTouchHandler;
import com.android.launcher3.touch.CustomTouchDelegate;
import com.android.launcher3.util.CancellableTask;
import com.android.launcher3.util.IntArray;
import com.android.launcher3.util.MultiPropertyFactory;
import com.android.launcher3.util.MultiTranslateDelegate;
import com.android.launcher3.util.SafeCloseable;
import com.android.launcher3.util.ShortcutUtil;
import com.android.launcher3.util.Themes;
import com.android.launcher3.views.ActivityContext;
import com.android.launcher3.views.FloatingIconViewCompanion;
import com.android.launcher3.widget.RoundedCornerEnforcement;
import com.android.launcher3.views.OptionsPopupView;

import java.text.NumberFormat;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;

/**
 * TextView that draws a bubble behind the text. We cannot use a LineBackgroundSpan
 * because we want to make the bubble taller than the text and TextView's clip is
 * too aggressive.
 */
public class BubbleTextView extends TextView implements ItemInfoUpdateReceiver,
        FloatingIconViewCompanion, DraggableView, Reorderable, Poppable, IconViewController,
        CustomTouchDelegate {

    public static final String TAG = "BubbleTextView";

    public static final int DISPLAY_WORKSPACE = 0;
    public static final int DISPLAY_ALL_APPS = 1;
    public static final int DISPLAY_FOLDER = 2;
    public static final int DISPLAY_TASKBAR = 5;
    public static final int DISPLAY_SEARCH_RESULT = 6;
    public static final int DISPLAY_SEARCH_RESULT_SMALL = 7;
    public static final int DISPLAY_PREDICTION_ROW = 8;
    public static final int DISPLAY_SEARCH_RESULT_APP_ROW = 9;

    private static final float MIN_LETTER_SPACING = -0.05f;
    private static final int MAX_SEARCH_LOOP_COUNT = 20;
    private static final Character NEW_LINE = '\n';
    private static final String EMPTY = "";
    private static final StringMatcherUtility.StringMatcher MATCHER =
            StringMatcherUtility.StringMatcher.getInstance();
    private static final int BOLD_TEXT_ADJUSTMENT = FONT_WEIGHT_BOLD - FONT_WEIGHT_NORMAL;

    private static final int[] STATE_PRESSED = new int[]{android.R.attr.state_pressed};

    private float mScaleForReorderBounce = 1f;

    private IntArray mBreakPointsIntArray;
    private CharSequence mLastOriginalText;
    private CharSequence mLastModifiedText;

    private static final Property<BubbleTextView, Float> DOT_SCALE_PROPERTY
            = new Property<BubbleTextView, Float>(Float.TYPE, "dotScale") {
        @Override
        public Float get(BubbleTextView bubbleTextView) {
            return bubbleTextView.mDotParams.scale;
        }

        @Override
        public void set(BubbleTextView bubbleTextView, Float value) {
            bubbleTextView.mDotParams.scale = value;
            bubbleTextView.invalidate();
        }
    };

    private final MultiTranslateDelegate mTranslateDelegate = new MultiTranslateDelegate(this);
    protected final ActivityContext mActivity;
    private FastBitmapDrawable mIcon;
    private DeviceProfile mDeviceProfile;
    private boolean mCenterVertically;

    protected int mDisplay;

    private final CheckLongPressHelper mLongPressHelper;
    private final Rect mTempIconBounds = new Rect();
    private com.android.launcher3.graphics.SelectionIndicatorRenderer mSelectionRenderer;
    // TODO(b/465247812): Remove this and overridden functions in favor of Kotlin interface
    //  delegation, upon file conversion to Kotlin.
    private final CustomEventsTouchHandler mCustomEventsTouchHandler;

    private boolean mLayoutHorizontal;
    private final boolean mIsRtl;
    private final int mIconSize;

    @ViewDebug.ExportedProperty(category = "launcher")
    private boolean mHideBadge = false;
    @ViewDebug.ExportedProperty(category = "launcher")
    private boolean mSkipUserBadge = false;
    @ViewDebug.ExportedProperty(category = "launcher")
    protected boolean mIsIconVisible = true;
    @ViewDebug.ExportedProperty(category = "launcher")
    private int mTextColor;
    @ViewDebug.ExportedProperty(category = "launcher")
    private ColorStateList mTextColorStateList;
    @ViewDebug.ExportedProperty(category = "launcher")
    private DotInfo mDotInfo;
    private final DotRenderer mDotRenderer;
    @ViewDebug.ExportedProperty(category = "launcher", deepExport = true)
    protected final DotRenderer.DrawParams mDotParams;
    private Animator mDotScaleAnim;
    private boolean mForceHideDot;
    private boolean mIsShowingMinimalPopup;

    // These fields, related to showing running apps, are only used for Taskbar.
    private final int mRunningAppIndicatorHeight;
    private final int mRunningAppIndicatorTopMargin;
    private final Paint mRunningAppIndicatorPaint;
    private final Rect mRunningAppIconBounds = new Rect();
    private RunningAppState mRunningAppState;

    @ViewDebug.ExportedProperty(category = "launcher")
    private int mLineIndicatorColor;
    @ViewDebug.ExportedProperty(category = "launcher")
    private float mLineIndicatorWidth;

    private final String mMinimizedStateDescription;
    private final String mRunningStateDescription;
    private static final int TEXT_ALPHA_CHANNEL_COUNT = 2;
    private static final int TEXT_ALPHA_INDEX_CONTAINER_VISIBILITY = 0;
    private static final int TEXT_ALPHA_INDEX_TRANSITION = 1;

    private final AnimatedFloat mTextAlpha = new AnimatedFloat(() -> {
        if (mTextColorStateList != null) {
            setTextColor(mTextColorStateList);
        } else {
            super.setTextColor(getModifiedColor());
        }
    }, 1f);
    private final MultiPropertyFactory<AnimatedFloat> mTextAlphaMultiPropertyFactory =
            new MultiPropertyFactory<>(
                    mTextAlpha,
                    AnimatedFloat.VALUE,
                    TEXT_ALPHA_CHANNEL_COUNT,
                    (a, b) -> a * b,
                    1f);

    @NonNull
    @Override
    public PoppableType getPoppableType() {
        return PoppableType.APP;
    }

    /**
     * Sets the visibility of the text container for a BubbleTextView
     *
     * @param visible defines whether we should make the container visible or invisible.
     */
    public void setContainerTextVisibility(boolean visible) {
        mTextAlphaMultiPropertyFactory.get(TEXT_ALPHA_INDEX_CONTAINER_VISIBILITY).setValue(
                visible ? 1f : 0f);
    }

    /**
     * Gets the alpha for text inside a BubbleTextView.
     *
     * @return a MultiProperty that has the alpha for the text.
     */
    @NonNull
    @Override
    public MultiPropertyFactory<AnimatedFloat>.MultiProperty getFloatingViewTextAlpha() {
        return mTextAlphaMultiPropertyFactory.get(TEXT_ALPHA_INDEX_TRANSITION);
    }

    @Override
    public boolean onDelegateTouchEvent(@NonNull MotionEvent event) {
        return mCustomEventsTouchHandler.onDelegateTouchEvent(event);
    }

    @Nullable
    @Override
    public CustomActionsListener getCustomActionsListener() {
        return mCustomEventsTouchHandler.getCustomActionsListener();
    }

    @Override
    public void setCustomActionsListener(@Nullable CustomActionsListener listener) {
        mCustomEventsTouchHandler.setCustomActionsListener(listener);
    }

    /**
     * Various options for the running state of an app.
     */
    public enum RunningAppState {
        NOT_RUNNING,
        RUNNING,
        MINIMIZED,
    }

    @ViewDebug.ExportedProperty(category = "launcher")
    private boolean mStayPressed;
    @ViewDebug.ExportedProperty(category = "launcher")
    private boolean mIgnorePressedStateChange;
    @ViewDebug.ExportedProperty(category = "launcher")
    private boolean mDisableRelayout = false;

    private boolean mShouldShowLabel;
    private boolean mThemeAllAppsIcons;
    private boolean mIsInAllAppsFolder;

    private CancellableTask mIconLoadRequest;

    private boolean mHighResUpdateInProgress = false;

    @Nullable private AdaptiveIconDrawable mSuperIconAdaptiveDrawable;
    @Nullable private Drawable mSuperIconBadge;
    private int mSuperIconBackgroundColor = 0;
    private boolean mIsLoadingSuperIcon = false;
    private boolean mSuperIconLoadAttempted = false;
    private boolean mSuperIconLoadedWithTheme = false;
    @Nullable private List<WorkspaceItemInfo> mSuperIconShortcuts;
    private final HashMap<WorkspaceItemInfo, FastBitmapDrawable> mThemedShortcutDrawables =
            new HashMap<>();
    private boolean mIsLoadingShortcuts = false;
    private final RectF[] mSlotBounds =
            new RectF[]{new RectF(), new RectF(), new RectF(), new RectF()};
    private final float[] mSlotPressScales = new float[]{1.0f, 1.0f, 1.0f, 1.0f};
    private final ValueAnimator[] mSlotPressAnimators = new ValueAnimator[4];
    private int mActivePressedSlot = -1;
    private int mLastClickedSlot = -1;
    private boolean mIsDrawingDragView = false;
    private float mSuperIconPressScale = 1.0f;
    @Nullable private ValueAnimator mSuperIconPressAnimator;
    private static final Interpolator OOS_PRESS_INTERPOLATOR =
            new PathInterpolator(0.4f, 0.0f, 0.2f, 1.0f);

    public BubbleTextView(Context context) {
        this(context, null, 0);
    }

    public BubbleTextView(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public BubbleTextView(Context context, AttributeSet attrs, int defStyle) {
        super(context, attrs, defStyle);
        mActivity = ActivityContext.lookupContext(context);
        mMinimizedStateDescription = getContext().getString(
                R.string.app_minimized_state_description);
        mRunningStateDescription = getContext().getString(R.string.app_running_state_description);

        TypedArray a = context.obtainStyledAttributes(attrs,
                R.styleable.BubbleTextView, defStyle, 0);
        mLayoutHorizontal = a.getBoolean(R.styleable.BubbleTextView_layoutHorizontal, false);
        mIsRtl = (getResources().getConfiguration().getLayoutDirection()
                == View.LAYOUT_DIRECTION_RTL);
        mDeviceProfile = mActivity.getDeviceProfile();
        mCenterVertically = a.getBoolean(R.styleable.BubbleTextView_centerVertically, false);

        mDisplay = a.getInteger(R.styleable.BubbleTextView_iconDisplay, DISPLAY_WORKSPACE);
        final int defaultIconSize;
        if (mDisplay == DISPLAY_WORKSPACE) {
            setTextSize(TypedValue.COMPLEX_UNIT_PX,
                    mDeviceProfile.getWorkspaceProfile().getIconTextSizePx());
            setCompoundDrawablePadding(
                    mDeviceProfile.getWorkspaceProfile().getIconDrawablePaddingPx());
            defaultIconSize = mDeviceProfile.getWorkspaceProfile().getIconSizePx();
            setCenterVertically(mDeviceProfile.getWorkspaceProfile().getIconCenterVertically());
            mShouldShowLabel = SHOW_DESKTOP_LABELS.get(context);
        } else if (mDisplay == DISPLAY_ALL_APPS || mDisplay == DISPLAY_PREDICTION_ROW
                || mDisplay == DISPLAY_SEARCH_RESULT_APP_ROW) {
            setTextSize(TypedValue.COMPLEX_UNIT_PX,
                    mDeviceProfile.getAllAppsProfile().getIconTextSizePx());
            setCompoundDrawablePadding(
                    mDeviceProfile.getAllAppsProfile().getIconDrawablePaddingPx());
            defaultIconSize = mDeviceProfile.getAllAppsProfile().getIconSizePx();
            mShouldShowLabel = SHOW_DRAWER_LABELS.get(context);
            mThemeAllAppsIcons = ALLAPPS_THEMED_ICONS.get(context);
        } else if (mDisplay == DISPLAY_FOLDER) {
            setTextSize(TypedValue.COMPLEX_UNIT_PX,
                    mDeviceProfile.getFolderProfile().getChildTextSizePx());
            setCompoundDrawablePadding(
                    mDeviceProfile.getFolderProfile().getChildDrawablePaddingPx());
            defaultIconSize = mDeviceProfile.getFolderProfile().getChildIconSizePx();
            mShouldShowLabel = SHOW_DESKTOP_LABELS.get(context);
            mThemeAllAppsIcons = ALLAPPS_THEMED_ICONS.get(context);
        } else if (mDisplay == DISPLAY_SEARCH_RESULT) {
            setTextSize(TypedValue.COMPLEX_UNIT_PX,
                    mDeviceProfile.getAllAppsProfile().getIconTextSizePx());
            defaultIconSize = getResources().getDimensionPixelSize(R.dimen.search_row_icon_size);
            mShouldShowLabel = SHOW_DESKTOP_LABELS.get(context);
        } else if (mDisplay == DISPLAY_SEARCH_RESULT_SMALL) {
            defaultIconSize = getResources().getDimensionPixelSize(
                    R.dimen.search_row_small_icon_size);
            mShouldShowLabel = SHOW_DESKTOP_LABELS.get(context);
        } else if (mDisplay == DISPLAY_TASKBAR) {
            float iconSize;
            if (mDeviceProfile.getTaskbarProfile().isTransientTaskbar()) {
                iconSize = getResources().getDimension(R.dimen.transient_taskbar_icon_size);
            } else {
                iconSize = getResources().getDimension(R.dimen.persistent_taskbar_icon_size);
            }
            defaultIconSize = (int) iconSize;
        } else {
            // widget_selection or shortcut_popup
            defaultIconSize = mDeviceProfile.getWorkspaceProfile().getIconSizePx();
            mShouldShowLabel = SHOW_DESKTOP_LABELS.get(context);
        }


        mIconSize = a.getDimensionPixelSize(R.styleable.BubbleTextView_iconSizeOverride,
                defaultIconSize);
        a.recycle();

        mRunningAppIndicatorHeight =
                getResources().getDimensionPixelSize(R.dimen.taskbar_running_app_indicator_height);
        mRunningAppIndicatorTopMargin =
                getResources().getDimensionPixelSize(
                        R.dimen.taskbar_running_app_indicator_top_margin);
        mRunningAppIndicatorPaint = new Paint();

        mLongPressHelper = new CheckLongPressHelper(this);

        // CustomEventsTouchHandler is initialized with a default touch handler to ensure standard
        // touch behaviors (like long presses and clicks) are preserved when no custom actions
        // listener is set. Additionally, it utilizes `shouldIgnoreTouchDown` to filter out
        // touch events in non-interactive padding areas, preventing unintended interactions.
        mCustomEventsTouchHandler = new CustomEventsTouchHandler(this, (event) -> {
            if (isLongClickable()) {
                super.onTouchEvent(event);
                mLongPressHelper.onTouchEvent(event);
                // Keep receiving the rest of the events
                return true;
            } else {
                return super.onTouchEvent(event);
            }
        }, this::shouldIgnoreTouchDown);

        mDotParams = new DotRenderer.DrawParams();
        mDotParams.setDotColor(Themes.getAttrColor(context, R.attr.notificationDotColor));

        if (mDisplay == DISPLAY_ALL_APPS) {
            mDotRenderer = new DotRenderer(
                    mActivity.getDeviceProfile().getAllAppsProfile().getIconSizePx()
            );

            // Do not use normalized info, as we account for normalization in iconBounds
            mDotParams.shapeInfo = IconShapeInfo.DEFAULT;
        } else {
            mDotRenderer = new DotRenderer(
                    mActivity.getDeviceProfile().getWorkspaceProfile().getIconSizePx()
            );
            mDotParams.shapeInfo = ThemeManager.INSTANCE.get(context)
                    .getIconState().getIconShapeInfo();
        }

        setEllipsize(TruncateAt.END);
        setAccessibilityDelegate(mActivity.getAccessibilityDelegate());

        setContainerTextVisibility(mDisplay != DISPLAY_TASKBAR);
    }

    @Override
    protected void onFocusChanged(boolean focused, int direction, Rect previouslyFocusedRect) {
        // Disable marques when not focused to that, so that updating text does not cause relayout.
        setEllipsize(focused ? TruncateAt.MARQUEE : TruncateAt.END);
        super.onFocusChanged(focused, direction, previouslyFocusedRect);
    }

    public void setHideBadge(boolean hideBadge) {
        mHideBadge = hideBadge;
    }

    public void setSkipUserBadge(boolean skipUserBadge) {
        mSkipUserBadge = skipUserBadge;
    }

    /**
     * Resets the view so it can be recycled.
     */
    public void reset() {
        mDotInfo = null;
        cancelDotScaleAnim();
        mDotParams.scale = 0f;
        mForceHideDot = false;
        setBackground(null);
        configureMinimalPopup(false);

        mLineIndicatorColor = Color.TRANSPARENT;
        mLineIndicatorWidth = 0;

        setTag(null);
        if (mIconLoadRequest != null) {
            mIconLoadRequest.cancel();
            mIconLoadRequest = null;
        }
        mSuperIconAdaptiveDrawable = null;
        mSuperIconBadge = null;
        mSuperIconBackgroundColor = 0;
        mSuperIconLoadAttempted = false;
        mIsLoadingSuperIcon = false;
        mSuperIconShortcuts = null;
        mThemedShortcutDrawables.clear();
        mIsLoadingShortcuts = false;
        mActivePressedSlot = -1;
        mLastClickedSlot = -1;
        resetSuperIconPressState();
        // Reset any shifty arrangements in case animation is disrupted.
        setPivotY(0);
        setAlpha(1);
        setScaleY(1);
        setTranslationY(0);
        setMaxLines(1);
        setVisibility(VISIBLE);
    }

    private void cancelDotScaleAnim() {
        if (mDotScaleAnim != null) {
            mDotScaleAnim.cancel();
        }
    }

    public void animateDotScale(float... dotScales) {
        cancelDotScaleAnim();
        mDotScaleAnim = ObjectAnimator.ofFloat(this, DOT_SCALE_PROPERTY, dotScales);
        mDotScaleAnim.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                mDotScaleAnim = null;
            }
        });
        mDotScaleAnim.start();
    }

    @Override
    public void setAccessibilityDelegate(AccessibilityDelegate delegate) {
        if (delegate instanceof BaseAccessibilityDelegate) {
            super.setAccessibilityDelegate(delegate);
        } else {
            // NO-OP
            // Workaround for b/129745295 where RecyclerView is setting our Accessibility
            // delegate incorrectly. There are no cases when we shouldn't be using the
            // LauncherAccessibilityDelegate for BubbleTextView.
        }
    }

    @UiThread
    public void applyFromWorkspaceItem(WorkspaceItemInfo info) {
        setItemInfo(info);
        applyIconAndLabel(info);

        // NOTE: We do not verify high res immediately for workspace items as doing so would result
        // in eager loading of icons for foldered items which should instead be lazily loaded on
        // first open.

        applyDotState(info, false /* animate */);
        setDownloadStateContentDescription(info, info.getProgressLevel());
        if (isMultiSpan()) {
            loadSuperIconDrawableIfNecessary();
            loadSuperIconShortcutsIfNecessary();
        }
    }

    @UiThread
    public void applyFromApplicationInfo(AppInfo info) {
        applyIconAndLabel(info);
        setItemInfo(info);

        // Verify high res immediately
        verifyHighRes();

        applyDotState(info, false /* animate */);
        setDownloadStateContentDescription(info, info.getProgressLevel());
    }

    /**
     * Apply label and tag using a generic {@link ItemInfoWithIcon}
     */
    @UiThread
    public void applyFromItemInfoWithIcon(ItemInfoWithIcon info) {
        setItemInfo(info);
        applyIconAndLabel(info);

        // Verify high res immediately
        verifyHighRes();

        setDownloadStateContentDescription(info, info.getProgressLevel());
        if (isMultiSpan()) {
            loadSuperIconDrawableIfNecessary();
            loadSuperIconShortcutsIfNecessary();
        }
    }

    /**
     * Directly set the icon and label.
     */
    @UiThread
    public void applyIconAndLabel(Drawable icon, CharSequence title, CharSequence description) {
        applyCompoundDrawables(icon);
        applyLabel(title, description, false, false);
    }

    public void setRunningAppState(RunningAppState runningAppState) {
        mRunningAppState = runningAppState;
    }

    public RunningAppState getRunningAppState() {
        return mRunningAppState;
    }

    public int getLineIndicatorColor() {
        return mLineIndicatorColor;
    }

    public void setLineIndicatorColor(int lineIndicatorColor) {
        mLineIndicatorColor = lineIndicatorColor;
        invalidate();
    }

    public float getLineIndicatorWidth() {
        return mLineIndicatorWidth;
    }

    public void setLineIndicatorWidth(float lineIndicatorWidth) {
        mLineIndicatorWidth = lineIndicatorWidth;
        invalidate();
    }

    /** Returns the description of the icon based on its running state. */
    public String getIconStateDescription() {
        if (mRunningAppState == MINIMIZED) {
            return mMinimizedStateDescription;
        } else if (mRunningAppState == RUNNING) {
            return mRunningStateDescription;
        } else {
            return "";
        }
    }

    protected void setItemInfo(ItemInfoWithIcon itemInfo) {
        setTag(itemInfo);
    }

    @VisibleForTesting
    @UiThread
    public void applyIconAndLabel(ItemInfoWithIcon info) {
        FastBitmapDrawable oldIcon = mIcon;
        boolean isOldIconAutomated = oldIcon != null
                && oldIcon.getDelegate() instanceof AutomatedIconDelegate;
        boolean isItemAutomated = Flags.enableAppAutomationIndicator()
                && (info.runtimeStatusFlags & FLAG_AUTOMATED) != 0;

        if (isItemAutomated)  {
            // If icon is not already animated or underlying bitmap changed then replace it.
            if (!isOldIconAutomated || !mIcon.isSameInfo(info.bitmap)) {
                setIcon(newAutomatedIcon(getContext(), info, getIconCreationFlagsForInfo(info)));
            }
        } else if (hasPendingAnimationCompleted(mIcon) || !mIcon.isSameInfo(info.bitmap)
                || isOldIconAutomated) {
            // Set new, regular icon if loading completed, no longer automating, or bitmap changed
            setStandardIcon(info);
        }
        // Always check if we should update loading progress
        maybeApplyProgressLevel(info, oldIcon);
        applyLabel(info);
    }

    /**
     * Apply progress level to the icon if necessary
     */
    private void maybeApplyProgressLevel(ItemInfoWithIcon info, FastBitmapDrawable oldIcon) {
        if (!info.shouldShowPendingIcon() && hasPendingAnimationCompleted(oldIcon)) {
            return;
        }

        PreloadIconDelegate pendingIcon = applyProgressLevel(info);
        boolean isNoLongerPending = info instanceof WorkspaceItemInfo wii
                ? !wii.hasPromiseIconUi() : !info.isArchived();
        if (isNoLongerPending && info.getProgressLevel() == 100 && pendingIcon != null) {
            pendingIcon.maybePerformFinishedAnimation(oldIcon,
                    () -> setStandardIcon(
                            (getTag() instanceof ItemInfoWithIcon iiwi) ? iiwi : info));
        }
    }

    private void setStandardIcon(ItemInfoWithIcon info) {
        mSuperIconAdaptiveDrawable = null;
        mSuperIconBadge = null;
        mSuperIconBackgroundColor = 0;
        mSuperIconLoadAttempted = false;
        mIsLoadingSuperIcon = false;
        List<WorkspaceItemInfo> cached =
                SuperIconShortcutHelper.getCachedShortcuts(info);
        mSuperIconShortcuts = cached == null || cached.isEmpty()
                ? null : SuperIconShortcutHelper.resolveSelectedShortcuts(info, cached);
        mIsLoadingShortcuts = false;
        mActivePressedSlot = -1;
        mLastClickedSlot = -1;

        FastBitmapDrawable iconDrawable =
                info.newIcon(getContext(), getIconCreationFlagsForInfo(info));
        if (mIsShowingMinimalPopup) {
            iconDrawable.setAnimationEnabled(false);
        }

        // views may be recycled (Ex. folder items) and have stale ItemInfo so avoid animating.
        boolean isRecycled = getTag() != info;
        if (!isRecycled && getIcon() != null
                && getIcon().getDelegate() instanceof AutomatedIconDelegate aid) {
            aid.startExitAnimation(() -> {
                // Ensure view wasn't recycled for a different item while animation was running.
                if (getTag() == info) {
                    setIcon(iconDrawable);
                }
            });
            return;
        }
        setIcon(iconDrawable);
        if (isMultiSpan()) {
            loadSuperIconDrawableIfNecessary();
            loadSuperIconShortcutsIfNecessary();
        }
    }

    /**
     * Configures the BubbleTextView on long click disabling animations and hiding system shortcuts.
     *
     * @param shouldDisableAnimationAndShortcuts {@code true} to show the minimal popup and not show
     * long press animation and system shortcuts.
     * {@code false} to show long press animation and system shortcuts.
     */
    public void configureMinimalPopup(boolean shouldDisableAnimationAndShortcuts) {
        mIsShowingMinimalPopup = shouldDisableAnimationAndShortcuts;
    }

    public boolean getShowingMinimalPopup() {
        return mIsShowingMinimalPopup;
    }

    /**
     * Returns the creation flags to be used when generating icons for this view
     */
    @DrawableCreationFlags
    public int getIconCreationFlagsForInfo(ItemInfoWithIcon info) {
        // Set nonPendingIcon acts as a restart which should refresh the flag state when applicable.
        int flags = shouldUseTheme() ? FLAG_THEMED : 0;
        // Remove badge on icons smaller than 48dp. Except for in 2026 refresh which uses 40dp
        // for small icon.
        if (mHideBadge || mDisplay == DISPLAY_SEARCH_RESULT_SMALL) {
            flags |= FLAG_NO_BADGE;
        }
        if (mSkipUserBadge) {
            flags |= FLAG_SKIP_USER_BADGE;
        }
        return flags;
    }

    public void setIsInAllAppsFolder(boolean isInAllAppsFolder) {
        mIsInAllAppsFolder = isInAllAppsFolder;
    }

    protected boolean shouldUseTheme() {
        if (mDisplay == DISPLAY_FOLDER) {
            return mThemeAllAppsIcons || !mIsInAllAppsFolder;
        }
        boolean themeAllApps = mThemeAllAppsIcons
                && (mDisplay == DISPLAY_ALL_APPS || mDisplay == DISPLAY_PREDICTION_ROW
                        || mDisplay == DISPLAY_SEARCH_RESULT_APP_ROW);
        return mDisplay == DISPLAY_WORKSPACE || mDisplay == DISPLAY_TASKBAR || themeAllApps;
    }

    /**
     * Only if actual text can be displayed in two line, the {@code true} value will be effective.
     */
    protected boolean shouldUseTwoLine() {
        // For all apps and search UI, respect user selection in home settings. Note that all apps
        // cell spec can declare support for two line labels, but it's used primarily to decide
        // whether the BubbleTextView height needs to be increased to accommodate an extra line of
        // text.
        if (mDisplay == DISPLAY_ALL_APPS || mDisplay == DISPLAY_PREDICTION_ROW) {
            return mDeviceProfile.inv.enableTwoLinesInAllApps;
        }

        // Otherwise, show two lines if the cell declares it can fit two line label.
        return getCellSpecMaxTextLineCount() == 2;
    }

    /**
     * @return The number of lines the that the cell spec associated with the BubbleTextView
     * declared it can support.
     */
    private int getCellSpecMaxTextLineCount() {
        if (!enableScalabilityForDesktopExperience()) {
            return 1;
        }

        switch (mDisplay) {
            case DISPLAY_ALL_APPS, DISPLAY_PREDICTION_ROW -> {
                return mDeviceProfile.getAllAppsProfile().getMaxAllAppsTextLineCount();
            }
            case DISPLAY_WORKSPACE -> {
                return mDeviceProfile.getWorkspaceProfile().getMaxIconTextLineCount();
            }
            case DISPLAY_FOLDER -> {
                return mDeviceProfile.getFolderProfile().getMaxChildTextLineCount();
            }
        }
        return 1;
    }

    @UiThread
    public void applyLabel(ItemInfo info) {
        applyLabel(info.title, info.contentDescription,
                info instanceof ItemInfoWithIcon infoWithIcon
                && infoWithIcon.isInactiveArchive(), info.isDisabled());
    }

    /**
     * Directly sets the item label, without applying the icon.
     */
    @UiThread
    public void applyLabel(CharSequence label) {
        applyLabel(label, null, false, false);
    }

    private void applyLabel(@Nullable CharSequence label, @Nullable CharSequence contentDescription,
            boolean isTextWithArchivingIcon, boolean isItemDisabled) {
        if (mShouldShowLabel && label != null) {
            mLastOriginalText = label;
            mLastModifiedText = mLastOriginalText;
            mBreakPointsIntArray = StringMatcherUtility.getListOfBreakpoints(label, MATCHER);
            if (isTextWithArchivingIcon) {
                setTextWithArchivingIcon(label);
            } else {
                setText(label);
            }
        }
        if (contentDescription != null) {
            setContentDescription(isItemDisabled
                    ? getContext().getString(R.string.disabled_app_label, contentDescription)
                    : contentDescription);
        }
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        if (getTag() instanceof ItemInfoWithIcon infoWithIcon && infoWithIcon.isInactiveArchive()) {
            info.addAction(new AccessibilityNodeInfo.AccessibilityAction(
                    AccessibilityNodeInfoCompat.ACTION_CLICK,
                    getContext().getString(R.string.app_unarchiving_action)));
        }
    }

    /** This is used for testing to forcefully set the display. */
    @VisibleForTesting
    public void setDisplay(int display) {
        mDisplay = display;
    }

    /**
     * Overrides the default long press timeout.
     */
    public void setLongPressTimeoutFactor(float longPressTimeoutFactor) {
        mLongPressHelper.setLongPressTimeoutFactor(longPressTimeoutFactor);
    }

    @Override
    public void refreshDrawableState() {
        if (!mIgnorePressedStateChange) {
            super.refreshDrawableState();
        }
    }

    @Override
    protected int[] onCreateDrawableState(int extraSpace) {
        final int[] drawableState = super.onCreateDrawableState(extraSpace + 1);
        if (mStayPressed) {
            mergeDrawableStates(drawableState, STATE_PRESSED);
        }
        return drawableState;
    }

    /** Returns the icon for this view. */
    public FastBitmapDrawable getIcon() {
        return mIcon;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getAction() == MotionEvent.ACTION_DOWN
                && shouldIgnoreTouchDown(event.getX(), event.getY())) {
            return false;
        }

        if (hasQuickFunctions()) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN -> {
                    mActivePressedSlot = getSlotAt(event.getX(), event.getY());
                    mLastClickedSlot = mActivePressedSlot;
                    if (mActivePressedSlot >= 0) {
                        animateSlotPress(mActivePressedSlot, true);
                    }
                }
                case MotionEvent.ACTION_MOVE -> {
                    if (mActivePressedSlot >= 0) {
                        int currentSlot = getSlotAt(event.getX(), event.getY());
                        if (currentSlot != mActivePressedSlot) {
                            animateSlotPress(mActivePressedSlot, false);
                            mActivePressedSlot = -1;
                            mLastClickedSlot = -1;
                        }
                    }
                }
                case MotionEvent.ACTION_UP -> {
                    if (mActivePressedSlot >= 0) {
                        mLastClickedSlot = mActivePressedSlot;
                        animateSlotPress(mActivePressedSlot, false);
                        mActivePressedSlot = -1;
                    }
                }
                case MotionEvent.ACTION_CANCEL -> {
                    if (mActivePressedSlot >= 0) {
                        animateSlotPress(mActivePressedSlot, false);
                        mActivePressedSlot = -1;
                    }
                    mLastClickedSlot = -1;
                }
            }
        }
        return onDelegateTouchEvent(event);
    }

    @Override
    public boolean performClick() {
        if (hasQuickFunctions() && mLastClickedSlot > 0) {
            int slot = mLastClickedSlot;
            mLastClickedSlot = -1;
            int shortcutIndex = slot - 1;
            if (mSuperIconShortcuts != null && shortcutIndex < mSuperIconShortcuts.size()) {
                WorkspaceItemInfo shortcutItem = mSuperIconShortcuts.get(shortcutIndex);
                Launcher launcher = Launcher.getLauncher(getContext());
                if (launcher != null) {
                    playSoundEffect(SoundEffectConstants.CLICK);
                    ItemClickHandler.onClickAppShortcut(this, shortcutItem, launcher);
                    return true;
                }
            }
        }
        mLastClickedSlot = -1;
        return super.performClick();
    }

    @Override
    public boolean performLongClick() {
        mLastClickedSlot = -1;
        if (mActivePressedSlot >= 0) {
            animateSlotPress(mActivePressedSlot, false);
            mActivePressedSlot = -1;
        }
        return super.performLongClick();
    }

    public boolean hasQuickFunctions() {
        if (!isMultiSpan() || mSuperIconShortcuts == null || mSuperIconShortcuts.isEmpty()) {
            return false;
        }
        int spanX = getSpanX();
        int spanY = getSpanY();
        return (spanX == 2 && spanY == 1) || (spanX == 1 && spanY == 2)
                || (spanX == 2 && spanY == 2);
    }

    private int getSlotAt(float x, float y) {
        if (!hasQuickFunctions()) return -1;
        int count = getVisibleShortcutCount();
        for (int i = 0; i <= count; i++) {
            RectF bounds = new RectF();
            getSlotBounds(i, bounds);
            if (bounds.contains(x, y)) return i;
        }
        return -1;
    }

    private void animateSlotPress(int slotIndex, boolean pressed) {
        if (slotIndex < 0 || slotIndex >= mSlotPressScales.length) return;
        float targetScale = pressed ? 0.92f : 1.0f;
        if (mSlotPressAnimators[slotIndex] != null) {
            mSlotPressAnimators[slotIndex].cancel();
        }
        mSlotPressAnimators[slotIndex] = ValueAnimator.ofFloat(
                mSlotPressScales[slotIndex], targetScale);
        mSlotPressAnimators[slotIndex].setDuration(pressed ? 120 : 180);
        mSlotPressAnimators[slotIndex].setInterpolator(OOS_PRESS_INTERPOLATOR);
        final int index = slotIndex;
        mSlotPressAnimators[slotIndex].addUpdateListener(anim -> {
            mSlotPressScales[index] = (float) anim.getAnimatedValue();
            invalidate();
        });
        mSlotPressAnimators[slotIndex].start();
    }

    private int dpToPx(float dp) {
        return Math.round(dp * getResources().getDisplayMetrics().density);
    }

    /**
     * Returns true if the touch down at the provided position be ignored
     */
    protected boolean shouldIgnoreTouchDown(float x, float y) {
        if (isMultiSpan()) {
            return x < 0 || y < 0 || x > getWidth() || y > getHeight();
        }
        if (mDisplay == DISPLAY_TASKBAR) {
            // Allow touching within padding on taskbar, given icon sizes are smaller.
            return false;
        }
        return y < getPaddingTop()
                || x < getPaddingLeft()
                || y > getHeight() - getPaddingBottom()
                || x > getWidth() - getPaddingRight();
    }

    protected boolean shouldIgnoreTouchDown(MotionEvent event) {
        return shouldIgnoreTouchDown(event.getX(), event.getY());
    }

    void setStayPressed(boolean stayPressed) {
        mStayPressed = stayPressed;
        refreshDrawableState();
    }

    @Override
    public void onVisibilityAggregated(boolean isVisible) {
        super.onVisibilityAggregated(isVisible);
        if (mIcon != null) {
            mIcon.setVisible(isVisible, false);
        }
    }

    public void clearPressedBackground() {
        setPressed(false);
        setStayPressed(false);
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        // Unlike touch events, keypress event propagate pressed state change immediately,
        // without waiting for onClickHandler to execute. Disable pressed state changes here
        // to avoid flickering.
        mIgnorePressedStateChange = true;
        boolean result = super.onKeyUp(keyCode, event);
        mIgnorePressedStateChange = false;
        refreshDrawableState();
        return result;
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (isMultiSpan() && mSuperIconAdaptiveDrawable == null && !mIsLoadingSuperIcon) {
            loadSuperIconDrawableIfNecessary();
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        checkForEllipsis();
        if (isMultiSpan() && mSuperIconAdaptiveDrawable == null && !mIsLoadingSuperIcon) {
            loadSuperIconDrawableIfNecessary();
        }
    }

    @Override
    protected void onTextChanged(CharSequence text, int start, int lengthBefore, int lengthAfter) {
        super.onTextChanged(text, start, lengthBefore, lengthAfter);
        checkForEllipsis();
    }

    private void checkForEllipsis() {
        float width = getWidth() - getCompoundPaddingLeft() - getCompoundPaddingRight();
        if (width <= 0) {
            return;
        }
        setLetterSpacing(0);

        String text = getText().toString();
        TextPaint paint = getPaint();
        if (paint.measureText(text) < width) {
            return;
        }

        float spacing = findBestSpacingValue(paint, text, width, MIN_LETTER_SPACING);
        // Reset the paint value so that the call to TextView does appropriate diff.
        paint.setLetterSpacing(0);
        setLetterSpacing(spacing);
    }

    /**
     * Find the appropriate text spacing to display the provided text
     *
     * @param paint          the paint used by the text view
     * @param text           the text to display
     * @param allowedWidthPx available space to render the text
     * @param minSpacingEm   minimum spacing allowed between characters
     * @return the final textSpacing value
     * @see #setLetterSpacing(float)
     */
    private float findBestSpacingValue(TextPaint paint, String text, float allowedWidthPx,
            float minSpacingEm) {
        paint.setLetterSpacing(minSpacingEm);
        if (paint.measureText(text) > allowedWidthPx) {
            // If there is no result at high limit, we can do anything more
            return minSpacingEm;
        }

        float lowLimit = 0;
        float highLimit = minSpacingEm;

        for (int i = 0; i < MAX_SEARCH_LOOP_COUNT; i++) {
            float value = (lowLimit + highLimit) / 2;
            paint.setLetterSpacing(value);
            if (paint.measureText(text) < allowedWidthPx) {
                highLimit = value;
            } else {
                lowLimit = value;
            }
        }

        // At the end error on the higher side
        return highLimit;
    }

    @SuppressWarnings("wrongcall")
    protected void drawWithoutDot(Canvas canvas) {
        if (isMultiSpan()) {
            drawMultiSpanSuperIcon(canvas);
            drawMultiSpanLabel(canvas);
            return;
        }
        super.onDraw(canvas);
    }

    @Override
    public void onDraw(Canvas canvas) {
        drawSelectedBackgroundIfNecessary(canvas);
        if (isMultiSpan()) {
            drawMultiSpanSuperIcon(canvas);
            drawMultiSpanLabel(canvas);
            drawDotIfNecessary(canvas);
            drawSelectionIndicatorIfNecessary(canvas);
            return;
        }
        super.onDraw(canvas);
        drawDotIfNecessary(canvas);
        drawRunningAppIndicatorIfNecessary(canvas);
        drawSelectionIndicatorIfNecessary(canvas);
    }

    public void onResizeChanged() {
        resetSuperIconPressState();
        if (mIcon != null && mIconSize > 0) {
            mIcon.setBounds(0, 0, mIconSize, mIconSize);
        }
        applyCompoundDrawables(getIconOrTransparentColor());
        if (isMultiSpan()) {
            loadSuperIconDrawableIfNecessary();
            loadSuperIconShortcutsIfNecessary();
        }
        requestLayout();
        invalidate();
    }

    private void resetSuperIconPressState() {
        if (mSuperIconPressAnimator != null) {
            mSuperIconPressAnimator.cancel();
        }
        mSuperIconPressScale = 1.0f;
        for (int i = 0; i < mSlotPressScales.length; i++) {
            if (mSlotPressAnimators[i] != null) {
                mSlotPressAnimators[i].cancel();
            }
            mSlotPressScales[i] = 1.0f;
        }
    }

    @Nullable
    public AdaptiveIconDrawable getSuperIconAdaptiveDrawable() {
        return mSuperIconAdaptiveDrawable;
    }

    @Nullable
    public Drawable getSuperIconBadge() {
        return mSuperIconBadge;
    }

    public boolean isMultiSpan() {
        if (mDisplay != DISPLAY_WORKSPACE || mLayoutHorizontal) return false;
        return getSpanX() > 1 || getSpanY() > 1;
    }

    public int getSpanX() {
        if (getLayoutParams() instanceof com.android.launcher3.celllayout.CellLayoutLayoutParams lp) {
            return Math.max(1, lp.cellHSpan);
        }
        if (getTag() instanceof ItemInfo itemInfo) {
            return Math.max(1, itemInfo.spanX);
        }
        return 1;
    }

    public int getSpanY() {
        if (getLayoutParams() instanceof com.android.launcher3.celllayout.CellLayoutLayoutParams lp) {
            return Math.max(1, lp.cellVSpan);
        }
        if (getTag() instanceof ItemInfo itemInfo) {
            return Math.max(1, itemInfo.spanY);
        }
        return 1;
    }

    public Rect getMultiSpanBackgroundBounds() {
        Rect outBounds = new Rect();
        int spanX = getSpanX();
        int spanY = getSpanY();
        if (spanX <= 1 && spanY <= 1) {
            getIconBounds(outBounds);
            return outBounds;
        }

        int availableSpaceX = getWidth() > 0 ? getWidth() : getMeasuredWidth();
        int availableSpaceY = getHeight() > 0 ? getHeight() : getMeasuredHeight();
        int labelSpace = getMultiSpanLabelHeight() + getMultiSpanLabelGap();

        int borderX = mDeviceProfile.getWorkspaceIconProfile()
                .getCellLayoutBorderSpacePx().x;
        int borderY = mDeviceProfile.getWorkspaceIconProfile()
                .getCellLayoutBorderSpacePx().y;
        int cellWidth = Math.max(1,
                (availableSpaceX - (spanX - 1) * borderX) / spanX);
        int cellHeight = mDeviceProfile.getWorkspaceIconProfile().getCellSize().y;
        int visibleIconSize = Utilities.getIconVisibleSizePx(mIconSize);
        int iconLeftInCell = Math.max(0, (cellWidth - visibleIconSize) / 2);
        int folderWidth = spanX == 1
                ? Math.min(visibleIconSize, availableSpaceX)
                : Math.max(visibleIconSize, availableSpaceX - 2 * iconLeftInCell);

        int cellYPadding = mDeviceProfile.getWorkspaceIconProfile().getCellYPaddingPx();
        int cellContentHeight = mDeviceProfile.getWorkspaceIconProfile().getCellHeightPx();
        int iconTopInCell = shouldShowLabel()
                ? (cellYPadding >= 0 ? cellYPadding
                        : Math.max(0, (cellHeight - cellContentHeight) / 2))
                        + Math.max(0, (mIconSize - visibleIconSize) / 2)
                : Math.max(0, (cellHeight - visibleIconSize) / 2);

        int cardWidth;
        int cardHeight;
        int left;
        int top;
        if (spanY == 1) {
            cardWidth = folderWidth;
            cardHeight = Math.min(visibleIconSize, availableSpaceY);
        } else {
            cardWidth = folderWidth;
            int folderHeight = (spanY - 1) * (cellHeight + borderY) + visibleIconSize;
            cardHeight = Math.min(folderHeight,
                    Math.max(visibleIconSize, availableSpaceY - labelSpace));
        }
        top = Math.max(0, iconTopInCell);
        left = Math.max(0, (availableSpaceX - cardWidth) / 2);

        outBounds.set(left, top, left + cardWidth, top + cardHeight);
        return outBounds;
    }

    public float getIconBackgroundCornerRadius() {
        Rect bgBounds = getMultiSpanBackgroundBounds();
        float radius = RoundedCornerEnforcement.computeEnforcedRadius(getContext());
        if (radius <= 0) {
            radius = 24f * getResources().getDisplayMetrics().density;
        }
        return Math.min(radius, Math.min(bgBounds.width(), bgBounds.height()) / 2f);
    }

    public void getIconBackgroundPath(Path outPath) {
        outPath.reset();
        Rect bgBounds = getMultiSpanBackgroundBounds();
        float radius = getIconBackgroundCornerRadius();
        outPath.addRoundRect(new RectF(bgBounds), radius, radius, Path.Direction.CW);
    }

    public float getSuperIconPressScale() {
        return hasQuickFunctions() ? 1.0f : mSuperIconPressScale;
    }

    @Override
    public void setPressed(boolean pressed) {
        super.setPressed(pressed);
        if (!isMultiSpan() || hasQuickFunctions()) return;
        float targetScale = pressed ? 0.96f : 1.0f;
        if (mSuperIconPressAnimator != null) {
            mSuperIconPressAnimator.cancel();
        }
        mSuperIconPressAnimator = ValueAnimator.ofFloat(mSuperIconPressScale, targetScale);
        mSuperIconPressAnimator.setDuration(pressed ? 120 : 180);
        mSuperIconPressAnimator.setInterpolator(OOS_PRESS_INTERPOLATOR);
        mSuperIconPressAnimator.addUpdateListener(anim -> {
            mSuperIconPressScale = (float) anim.getAnimatedValue();
            invalidate();
        });
        mSuperIconPressAnimator.start();
    }

    private boolean isMonetThemeActive() {
        return shouldUseTheme()
                && ThemeManager.INSTANCE.get(getContext()).isIconThemeEnabled();
    }

    public void loadSuperIconDrawableIfNecessary() {
        if (!isMultiSpan() || mIsLoadingSuperIcon || mSuperIconLoadAttempted
                || mSuperIconAdaptiveDrawable != null) {
            return;
        }
        if (!(getTag() instanceof ItemInfo itemInfo)) return;
        final ItemInfoWithIcon iconInfo =
                itemInfo instanceof ItemInfoWithIcon info ? info : null;
        mIsLoadingSuperIcon = true;
        Rect bgBounds = getMultiSpanBackgroundBounds();
        final int width = bgBounds.width() > 0 ? bgBounds.width() : mIconSize;
        final int height = bgBounds.height() > 0 ? bgBounds.height() : mIconSize;
        final boolean useTheme = isMonetThemeActive();
        final Context context = getContext();
        com.android.launcher3.util.Executors.MODEL_EXECUTOR.getHandler()
                .postAtFrontOfQueue(() -> {
                    Pair<AdaptiveIconDrawable, Drawable> fullDrawable = null;
                    try {
                        fullDrawable = Utilities.getFullDrawable(
                                ActivityContext.lookupContext(context), itemInfo,
                                width, height, useTheme);
                    } catch (Exception e) {
                        Log.e(TAG, "Error loading drawable for expanded icon", e);
                    }
                    final Pair<AdaptiveIconDrawable, Drawable> result = fullDrawable;
                    final int appColor = getSuperIconBackgroundColor(
                            result == null ? null : result.first, iconInfo);
                    post(() -> {
                        mIsLoadingSuperIcon = false;
                        mSuperIconLoadAttempted = true;
                        mSuperIconBackgroundColor = appColor;
                        if (result != null && result.first != null) {
                            mSuperIconAdaptiveDrawable = result.first;
                            mSuperIconBadge = result.second;
                        }
                        mSuperIconLoadedWithTheme = useTheme;
                        invalidate();
                    });
                });
    }

    private static int getSuperIconBackgroundColor(
            @Nullable AdaptiveIconDrawable icon, @Nullable ItemInfoWithIcon info) {
        if (icon != null) {
            Drawable background = icon.getBackground();
            int color = sampleDrawableColor(background);
            if (Color.alpha(color) == 255) return color;
        }
        return info == null ? 0xFF2B2B2B : SuperIconGlyphRenderer.getAppColor(info);
    }

    private static int sampleDrawableColor(@Nullable Drawable drawable) {
        if (drawable == null) return Color.TRANSPARENT;
        try {
            if (drawable instanceof ColorDrawable colorDrawable) {
                return colorDrawable.getColor();
            }
            Bitmap bitmap = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bitmap);
            Rect previous = new Rect(drawable.getBounds());
            drawable.setBounds(0, 0, 4, 4);
            drawable.draw(canvas);
            drawable.setBounds(previous);
            int color = bitmap.getPixel(2, 2);
            bitmap.recycle();
            return color;
        } catch (Exception e) {
            return Color.TRANSPARENT;
        }
    }

    public void loadSuperIconShortcutsIfNecessary() {
        if (!isMultiSpan()) return;
        if (mSuperIconShortcuts != null || mIsLoadingShortcuts) return;
        if (!(getTag() instanceof ItemInfo itemInfo)) return;
        List<String> selectedIds = SuperIconShortcutHelper.getSelectedShortcutIds(itemInfo);
        if (selectedIds.isEmpty()) return;

        List<WorkspaceItemInfo> cached = SuperIconShortcutHelper.getCachedShortcuts(itemInfo);
        if (cached != null) {
            List<WorkspaceItemInfo> resolved =
                    SuperIconShortcutHelper.resolveSelectedShortcuts(itemInfo, cached);
            if (!resolved.isEmpty()) mSuperIconShortcuts = resolved;
            return;
        }

        mIsLoadingShortcuts = true;
        SuperIconShortcutHelper.loadShortcutsForApp(getContext(), itemInfo, shortcuts -> {
            mIsLoadingShortcuts = false;
            if (getTag() != itemInfo) return;
            List<WorkspaceItemInfo> resolved =
                    SuperIconShortcutHelper.resolveSelectedShortcuts(itemInfo, shortcuts);
            if (!resolved.isEmpty()) {
                mSuperIconShortcuts = resolved;
                invalidate();
            }
        });
    }

    public void setSuperIconShortcuts(@Nullable List<WorkspaceItemInfo> shortcuts) {
        mSuperIconShortcuts = shortcuts == null || shortcuts.isEmpty() ? null : shortcuts;
        mThemedShortcutDrawables.clear();
        mIsLoadingShortcuts = false;
        requestLayout();
        invalidate();
    }

    private int getMultiSpanLabelHeight() {
        if (!shouldShowLabel()) return 0;
        if (getLayout() != null && getLayout().getHeight() > 0) {
            return getLayout().getHeight();
        }
        Paint.FontMetrics fm = getPaint().getFontMetrics();
        return (int) Math.ceil(fm.bottom - fm.top) * getCellSpecMaxTextLineCount();
    }

    private int getMultiSpanLabelGap() {
        int glyphInset = Math.max(0, (mIconSize - Utilities.getIconVisibleSizePx(mIconSize)) / 2);
        return glyphInset + getCompoundDrawablePadding();
    }

    protected void drawMultiSpanSuperIcon(Canvas canvas) {
        if (!mIsIconVisible) return;
        Rect bgBounds = getMultiSpanBackgroundBounds();
        RectF bgRectF = new RectF(bgBounds);
        float radius = getIconBackgroundCornerRadius();

        canvas.save();
        if (!hasQuickFunctions() && mSuperIconPressScale != 1.0f) {
            canvas.scale(mSuperIconPressScale, mSuperIconPressScale,
                    bgRectF.centerX(), bgRectF.centerY());
        }
        Path clipPath = new Path();
        clipPath.addRoundRect(bgRectF, radius, radius, Path.Direction.CW);
        canvas.clipPath(clipPath);

        boolean useTheme = isMonetThemeActive();
        if (mSuperIconLoadedWithTheme != useTheme) {
            mSuperIconAdaptiveDrawable = null;
            mSuperIconBadge = null;
            mSuperIconBackgroundColor = 0;
            mThemedShortcutDrawables.clear();
            mSuperIconLoadAttempted = false;
            mIsLoadingSuperIcon = false;
        }
        if (mSuperIconAdaptiveDrawable == null && !mIsLoadingSuperIcon
                && !mSuperIconLoadAttempted) {
            loadSuperIconDrawableIfNecessary();
        }
        if (mSuperIconShortcuts == null && !mIsLoadingShortcuts) {
            loadSuperIconShortcutsIfNecessary();
        }

        drawSuperIconBackground(canvas, bgRectF, radius);
        if (hasQuickFunctions()) {
            drawQuickFunctionsContent(canvas);
        } else {
            Rect mainBounds = new Rect();
            getMainGlyphBounds(mainBounds);
            drawMainGlyph(canvas, mainBounds);
        }
        drawSuperIconBadge(canvas);
        canvas.restore();
    }

    private int getVisibleShortcutCount() {
        if (mSuperIconShortcuts == null || !(getTag() instanceof ItemInfo info)) return 0;
        return Math.min(SuperIconShortcutHelper.getMaxShortcutCount(info),
                mSuperIconShortcuts.size());
    }

    private void getSuperIconContentBounds(Rect outBounds) {
        Rect card = getMultiSpanBackgroundBounds();
        int padding = Math.round(Math.min(card.width(), card.height()) * 0.06f);
        outBounds.set(card);
        outBounds.inset(padding, padding);
    }

    private void getMainGlyphBounds(Rect outBounds) {
        Rect content = new Rect();
        getSuperIconContentBounds(content);
        int spanX = getSpanX();
        int spanY = getSpanY();
        int shortcutCount = getVisibleShortcutCount();
        if (shortcutCount <= 0) {
            int maxSize = Math.min(content.width(), content.height());
            int visibleIconSize = Utilities.getIconVisibleSizePx(mIconSize);
            int size = (spanX == 2 && spanY == 2)
                    ? maxSize : Math.min(visibleIconSize, maxSize);
            int left = content.centerX() - size / 2;
            int top = content.centerY() - size / 2;
            outBounds.set(left, top, left + size, top + size);
            return;
        }

        if (spanX == 2 && spanY == 2) {
            int cellWidth = content.width() / 2;
            int cellHeight = content.height() / 2;
            int column = mIsRtl ? 1 : 0;
            int cellLeft = content.left + column * cellWidth;
            int size = Math.min(cellWidth, cellHeight);
            int left = cellLeft + (cellWidth - size) / 2;
            int top = content.top + (cellHeight - size) / 2;
            outBounds.set(left, top, left + size, top + size);
        } else if (spanX == 2 && spanY == 1) {
            int cell = Math.min(content.height(), content.width());
            int left = mIsRtl ? content.right - cell : content.left;
            outBounds.set(left, content.top, left + cell, content.top + cell);
        } else {
            int cell = Math.min(content.width(), content.height());
            outBounds.set(content.left, content.top, content.left + cell,
                    content.top + cell);
        }
    }

    private void getShortcutSlotBounds(int shortcutIndex, RectF outBounds) {
        Rect content = new Rect();
        getSuperIconContentBounds(content);
        int spanX = getSpanX();
        int spanY = getSpanY();
        int count = getVisibleShortcutCount();

        if (spanX == 2 && spanY == 2) {
            int cellWidth = content.width() / 2;
            int cellHeight = content.height() / 2;
            int row;
            int column;
            switch (shortcutIndex) {
                case 0 -> {
                    row = 0;
                    column = 1;
                }
                case 1 -> {
                    row = 1;
                    column = 0;
                }
                default -> {
                    row = 1;
                    column = 1;
                }
            }
            if (mIsRtl) column = 1 - column;
            int cellLeft = content.left + column * cellWidth;
            int cellTop = content.top + row * cellHeight;
            float diameter = Math.min(cellWidth, cellHeight) * 0.72f;
            float centerX = cellLeft + cellWidth / 2f;
            float centerY = cellTop + cellHeight / 2f;
            outBounds.set(centerX - diameter / 2f, centerY - diameter / 2f,
                    centerX + diameter / 2f, centerY + diameter / 2f);
        } else if (spanX == 2 && spanY == 1) {
            int mainCell = Math.min(content.height(), content.width());
            float slotWidth = (content.width() - mainCell) / (float) Math.max(1, count);
            int orderedIndex = mIsRtl ? count - 1 - shortcutIndex : shortcutIndex;
            float slotLeft = mIsRtl
                    ? content.right - mainCell - (orderedIndex + 1) * slotWidth
                    : content.left + mainCell + orderedIndex * slotWidth;
            float diameter = Math.min(content.height(), slotWidth) * 0.72f;
            float centerX = slotLeft + slotWidth / 2f;
            float centerY = content.centerY();
            outBounds.set(centerX - diameter / 2f, centerY - diameter / 2f,
                    centerX + diameter / 2f, centerY + diameter / 2f);
        } else {
            int mainCell = Math.min(content.width(), content.height());
            float slotHeight = (content.height() - mainCell) / (float) Math.max(1, count);
            float slotTop = content.top + mainCell + shortcutIndex * slotHeight;
            float diameter = Math.min(content.width(), slotHeight) * 0.72f;
            float centerX = content.centerX();
            float centerY = slotTop + slotHeight / 2f;
            outBounds.set(centerX - diameter / 2f, centerY - diameter / 2f,
                    centerX + diameter / 2f, centerY + diameter / 2f);
        }
    }

    private void getSlotBounds(int slotIndex, RectF outBounds) {
        if (slotIndex == 0) {
            Rect mainBounds = new Rect();
            getMainGlyphBounds(mainBounds);
            outBounds.set(mainBounds);
        } else {
            getShortcutSlotBounds(slotIndex - 1, outBounds);
        }
    }

    private void drawSuperIconBackground(Canvas canvas, RectF bounds, float radius) {
        int color = mSuperIconBackgroundColor;
        if (Color.alpha(color) == 0) {
            color = getTag() instanceof ItemInfoWithIcon info
                    ? SuperIconGlyphRenderer.getAppColor(info) : 0xFF2B2B2B;
            mSuperIconBackgroundColor = color;
        }
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(color);
        canvas.drawRoundRect(bounds, radius, radius, paint);
    }

    private void drawQuickFunctionsContent(Canvas canvas) {
        Rect mainBounds = new Rect();
        getMainGlyphBounds(mainBounds);
        canvas.save();
        if (mSlotPressScales[0] != 1.0f) {
            canvas.scale(mSlotPressScales[0], mSlotPressScales[0],
                    mainBounds.exactCenterX(), mainBounds.exactCenterY());
        }
        drawMainGlyph(canvas, mainBounds);
        canvas.restore();

        boolean themed = isMonetThemeActive();
        Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        int count = getVisibleShortcutCount();
        for (int i = 0; i < count; i++) {
            RectF slot = new RectF();
            getShortcutSlotBounds(i, slot);
            int slotIndex = i + 1;
            canvas.save();
            if (mSlotPressScales[slotIndex] != 1.0f) {
                canvas.scale(mSlotPressScales[slotIndex], mSlotPressScales[slotIndex],
                        slot.centerX(), slot.centerY());
            }
            drawShortcutCircleButton(canvas, slot, mSuperIconShortcuts.get(i), themed,
                    bitmapPaint);
            canvas.restore();
        }
    }

    private void drawMainGlyph(Canvas canvas, Rect bounds) {
        if (bounds.width() <= 0 || bounds.height() <= 0) return;
        if (mSuperIconAdaptiveDrawable != null) {
            int visibleSize = Math.min(bounds.width(), bounds.height());
            int drawSize = Math.round(visibleSize / ICON_VISIBLE_AREA_FACTOR);
            int left = bounds.centerX() - drawSize / 2;
            int top = bounds.centerY() - drawSize / 2;
            Rect previous = new Rect(mSuperIconAdaptiveDrawable.getBounds());
            mSuperIconAdaptiveDrawable.setBounds(left, top, left + drawSize, top + drawSize);
            mSuperIconAdaptiveDrawable.draw(canvas);
            mSuperIconAdaptiveDrawable.setBounds(previous);
            return;
        }
        int size = Math.min(bounds.width(), bounds.height());
        drawAppIconGlyph(canvas, bounds.exactCenterX(), bounds.exactCenterY(), size);
    }

    @Nullable
    private FastBitmapDrawable getThemedShortcutDrawable(WorkspaceItemInfo shortcut) {
        FastBitmapDrawable drawable = mThemedShortcutDrawables.get(shortcut);
        if (drawable == null) {
            drawable = shortcut.newIcon(getContext(), BitmapInfo.FLAG_THEMED);
            mThemedShortcutDrawables.put(shortcut, drawable);
        }
        return drawable;
    }

    private void drawShortcutCircleButton(Canvas canvas, RectF bounds,
            @Nullable WorkspaceItemInfo shortcutItem, boolean themed, Paint bitmapPaint) {
        if (themed && shortcutItem != null) {
            FastBitmapDrawable themedDrawable = getThemedShortcutDrawable(shortcutItem);
            if (themedDrawable != null) {
                themedDrawable.setBounds(Math.round(bounds.left), Math.round(bounds.top),
                        Math.round(bounds.right), Math.round(bounds.bottom));
                themedDrawable.draw(canvas);
                return;
            }
        }
        float radius = Math.min(bounds.width(), bounds.height()) / 2f;
        float cx = bounds.centerX();
        float cy = bounds.centerY();
        Path circlePath = new Path();
        circlePath.addCircle(cx, cy, radius, Path.Direction.CW);
        Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        fillPaint.setStyle(Paint.Style.FILL);
        fillPaint.setColor(Color.WHITE);
        canvas.drawPath(circlePath, fillPaint);

        Bitmap glyph = SuperIconShortcutHelper.getShortcutGlyph(shortcutItem, themed);
        if (glyph == null && shortcutItem != null && shortcutItem.bitmap != null) {
            glyph = shortcutItem.bitmap.icon;
        }
        if (glyph != null && !glyph.isRecycled()) {
            float glyphSize = radius * 1.12f;
            RectF dest = new RectF(cx - glyphSize / 2f, cy - glyphSize / 2f,
                    cx + glyphSize / 2f, cy + glyphSize / 2f);
            canvas.drawBitmap(glyph, null, dest, bitmapPaint);
        }

        float strokeWidth = Math.max(1f, getResources().getDisplayMetrics().density);
        Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeWidth(strokeWidth);
        strokePaint.setColor(0x1F000000);
        canvas.drawCircle(cx, cy, radius - strokeWidth / 2f, strokePaint);
    }

    private void drawSuperIconBadge(Canvas canvas) {
        if (mSuperIconBadge == null) return;
        Rect mainBounds = new Rect();
        getMainGlyphBounds(mainBounds);
        int badgeSize = LauncherIcons.getBadgeSizeForIconSize(mIconSize);
        badgeSize = Math.min(badgeSize, Math.max(1, Math.min(mainBounds.width(),
                mainBounds.height()) / 3));
        int padding = Math.round(2 * getResources().getDisplayMetrics().density);
        int right = mainBounds.right - padding;
        int bottom = mainBounds.bottom - padding;
        int left = right - badgeSize;
        int top = bottom - badgeSize;
        mSuperIconBadge.setBounds(left, top, right, bottom);
        mSuperIconBadge.draw(canvas);
    }

    private void drawAppIconGlyph(Canvas canvas, float cx, float cy, int glyphTargetSize) {
        // Fallback while the plate-less glyph is still loading.
        if (mIcon != null) {
            Rect prevBounds = new Rect(mIcon.getBounds());
            int iconLeft = Math.round(cx - glyphTargetSize / 2f);
            int iconTop = Math.round(cy - glyphTargetSize / 2f);
            mIcon.setBounds(iconLeft, iconTop, iconLeft + glyphTargetSize,
                    iconTop + glyphTargetSize);
            mIcon.draw(canvas);
            mIcon.setBounds(prevBounds);
        }
    }

    protected void drawMultiSpanLabel(Canvas canvas) {
        if (mIsDrawingDragView || !shouldShowLabel()) return;
        if (!shouldTextBeVisible() || TextUtils.isEmpty(getText()) || getLayout() == null) {
            return;
        }
        Rect bgBounds = getMultiSpanBackgroundBounds();
        int textWidth = getLayout().getWidth();
        int textHeight = getLayout().getHeight();
        int textLeft = bgBounds.centerX() - textWidth / 2;
        int textTop = bgBounds.bottom + getMultiSpanLabelGap();
        int maxTop = getHeight() - textHeight;
        if (textTop > maxTop) textTop = maxTop;
        textTop = Math.max(bgBounds.bottom, textTop);

        canvas.save();
        canvas.translate(getScrollX() + textLeft, getScrollY() + textTop);
        getPaint().setColor(getCurrentTextColor());
        getPaint().drawableState = getDrawableState();
        getLayout().draw(canvas);
        canvas.restore();
    }

    /**
     * Helper method to render selection indicator.
     */
    public void drawSelectionIndicatorIfNecessary(Canvas canvas) {
        if (mActivity instanceof Launcher launcher && launcher.isInState(LauncherState.EDIT_MODE)) {
            Object tag = getTag();
            if (tag instanceof ItemInfo info) {
                if (info.container != com.android.launcher3.LauncherSettings.Favorites.CONTAINER_DESKTOP &&
                    info.container != com.android.launcher3.LauncherSettings.Favorites.CONTAINER_HOTSEAT) {
                    return;
                }
                if (mSelectionRenderer == null) {
                    mSelectionRenderer = new com.android.launcher3.graphics.SelectionIndicatorRenderer(getContext());
                }
                boolean isSelected = launcher.getMultiSelectController().isSelected(info);
                getIconBounds(mTempIconBounds);

                final int scrollX = getScrollX();
                final int scrollY = getScrollY();
                canvas.translate(scrollX, scrollY);
                mSelectionRenderer.draw(canvas, mTempIconBounds, isSelected, mDeviceProfile.getWorkspaceIconProfile().getIconSizePx());
                canvas.translate(-scrollX, -scrollY);
            }
        }
    }

    protected void drawSelectedBackgroundIfNecessary(Canvas canvas) {
        // FolderIcons and AppPairIcons draw the workspace highlight themselves.
        if (isSelected() && !(getParent() instanceof FolderIcon)
                && !(getParent() instanceof AppPairIcon)) {
            drawWorkspaceItemSelectionHighlight(canvas, this);
        }
    }

    /**
     * Draws the notification dot in the top right corner of the icon bounds.
     *
     * @param canvas The canvas to draw to.
     */
    protected void drawDotIfNecessary(Canvas canvas) {
        if (!mForceHideDot && (hasDot() || mDotParams.scale > 0)) {
            if (isMultiSpan() && getVisibleShortcutCount() > 0) {
                getMainGlyphBounds(mDotParams.iconBounds);
            } else {
                getIconBounds(mDotParams.iconBounds);
            }
            Utilities.scaleRectAboutCenter(mDotParams.iconBounds, ICON_VISIBLE_AREA_FACTOR);
            final int scrollX = getScrollX();
            final int scrollY = getScrollY();
            canvas.translate(scrollX, scrollY);
            mDotRenderer.draw(canvas, mDotParams);
            canvas.translate(-scrollX, -scrollY);
        }
    }

    /** Draws a background behind the App Title label when required. **/
    public void drawAppContrastTile(Canvas canvas) {
        RectF appTitleBounds;
        Paint.FontMetrics fm = getPaint().getFontMetrics();
        Rect tmpRect = new Rect();
        getDrawingRect(tmpRect);
        CharSequence text = getText();

        int mAppTitleHorizontalPadding = getResources().getDimensionPixelSize(
                R.dimen.app_title_pill_horizontal_padding);
        int mRoundRectPadding = getResources().getDimensionPixelSize(
                R.dimen.app_title_pill_round_rect_padding);

        float titleLength = (getPaint().measureText(text, 0, text.length())
                + (mAppTitleHorizontalPadding + mRoundRectPadding) * 2);
        titleLength = Math.min(titleLength, tmpRect.width());
        appTitleBounds = new RectF((tmpRect.width() - titleLength) / 2.f - getCompoundPaddingLeft(),
                0, (tmpRect.width() + titleLength) / 2.f + getCompoundPaddingRight(),
                (int) Math.ceil(fm.bottom - fm.top));
        appTitleBounds.inset((mAppTitleHorizontalPadding) * 2, 0);


        if (mIcon != null) {
            Rect iconBounds = new Rect();
            getIconBounds(iconBounds);
            int textStart = iconBounds.bottom + getCompoundDrawablePadding();
            appTitleBounds.offset(0, textStart);
        }

        canvas.drawRoundRect(appTitleBounds, appTitleBounds.height() / 2,
                appTitleBounds.height() / 2,
                PillColorProvider.getInstance(getContext()).getAppTitlePillPaint());
    }

    /** Draws a line under the app icon if this is representing a running app in Desktop Mode. */
    protected void drawRunningAppIndicatorIfNecessary(Canvas canvas) {
        if (mDisplay != DISPLAY_TASKBAR
                || Float.compare(mLineIndicatorWidth, 0) == 0
                || mLineIndicatorColor == Color.TRANSPARENT) {
            return;
        }
        getIconBounds(mRunningAppIconBounds);
        Utilities.scaleRectAboutCenter(mRunningAppIconBounds, ICON_VISIBLE_AREA_FACTOR);

        float taskbarAppRunningStateAnimOffset =
                mTranslateDelegate.getTranslationY(INDEX_TASKBAR_APP_RUNNING_STATE_ANIM).getValue();
        final float indicatorTop = mRunningAppIconBounds.bottom
                + mRunningAppIndicatorTopMargin
                - taskbarAppRunningStateAnimOffset;
        final float cornerRadius = mRunningAppIndicatorHeight / 2f;
        mRunningAppIndicatorPaint.setColor(mLineIndicatorColor);

        canvas.drawRoundRect(
                mRunningAppIconBounds.centerX() - mLineIndicatorWidth / 2f,
                indicatorTop,
                mRunningAppIconBounds.centerX() + mLineIndicatorWidth / 2f,
                indicatorTop + mRunningAppIndicatorHeight,
                cornerRadius,
                cornerRadius,
                mRunningAppIndicatorPaint);
    }

    @Override
    public void setForceHideDot(boolean forceHideDot) {
        if (mForceHideDot == forceHideDot) {
            return;
        }
        mForceHideDot = forceHideDot;

        if (forceHideDot) {
            invalidate();
        } else if (hasDot()) {
            animateDotScale(0, 1);
        }
    }

    @VisibleForTesting
    public boolean getForceHideDot() {
        return mForceHideDot;
    }

    public boolean hasDot() {
        return mDotInfo != null;
    }

    /**
     * Get the icon bounds on the view depending on the layout type.
     */
    public void getIconBounds(Rect outBounds) {
        if (isMultiSpan()) {
            outBounds.set(getMultiSpanBackgroundBounds());
            return;
        }
        getIconBounds(mIconSize, outBounds);
    }

    /**
     * Get the icon bounds on the view depending on the layout type.
     */
    public void getIconBounds(int iconSize, Rect outBounds) {
        outBounds.set(0, 0, iconSize, iconSize);
        if (mLayoutHorizontal) {
            int top = (getHeight() - iconSize) / 2;
            if (mIsRtl) {
                outBounds.offsetTo(getWidth() - iconSize - getPaddingRight(), top);
            } else {
                outBounds.offsetTo(getPaddingLeft(), top);
            }
        } else {
            outBounds.offset((getWidth() - iconSize) / 2, getPaddingTop());
        }
    }

    /**
     * Sets whether the layout is horizontal.
     */
    public void setLayoutHorizontal(boolean layoutHorizontal) {
        if (mLayoutHorizontal == layoutHorizontal) {
            return;
        }

        mLayoutHorizontal = layoutHorizontal;
        applyCompoundDrawables(getIconOrTransparentColor());
    }

    /**
     * Sets whether to vertically center the content.
     */
    public void setCenterVertically(boolean centerVertically) {
        mCenterVertically = centerVertically;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int height = MeasureSpec.getSize(heightMeasureSpec);
        boolean multiSpan = isMultiSpan();
        if (multiSpan) {
            setPadding(0, 0, 0, 0);
        } else if (mCenterVertically || (!mShouldShowLabel && !mLayoutHorizontal)) {
            int cellHeightPx;
            if (mShouldShowLabel) {
                Paint.FontMetrics fm = getPaint().getFontMetrics();
                cellHeightPx = mIconSize + getCompoundDrawablePadding() +
                        (int) Math.ceil(fm.bottom - fm.top) * getCellSpecMaxTextLineCount();
            } else {
                cellHeightPx = mIconSize;
            }
            setPadding(getPaddingLeft(), (height - cellHeightPx) / 2, getPaddingRight(),
                    getPaddingBottom());
        }
        if (!multiSpan && shouldDrawAppContrastTile()) {
            int mAppTitleHorizontalPadding = getResources().getDimensionPixelSize(
                    R.dimen.app_title_pill_horizontal_padding);
            int mRoundRectPadding = getResources().getDimensionPixelSize(
                    R.dimen.app_title_pill_round_rect_padding);

            setPadding(mAppTitleHorizontalPadding + mRoundRectPadding, getPaddingTop(),
                    mAppTitleHorizontalPadding + mRoundRectPadding,
                    getPaddingBottom());
        }

        if (shouldUseTwoLine() && (mLastOriginalText != null)) {
            int allowedVerticalSpace = height - getPaddingTop() - getPaddingBottom()
                    - (mIcon != null ? mIconSize + getCompoundDrawablePadding() : 0);
            CharSequence modifiedString = modifyTitleToSupportMultiLine(
                    MeasureSpec.getSize(widthMeasureSpec) - getCompoundPaddingLeft()
                            - getCompoundPaddingRight(),
                    allowedVerticalSpace,
                    mLastOriginalText,
                    getPaint(),
                    mBreakPointsIntArray,
                    getLineSpacingMultiplier(),
                    getLineSpacingExtra());
            if (!TextUtils.equals(modifiedString, mLastModifiedText)) {
                mLastModifiedText = modifiedString;
                if (getTag() instanceof ItemInfoWithIcon infoWithIcon
                        && infoWithIcon.isInactiveArchive()) {
                    setTextWithArchivingIcon(modifiedString);
                } else {
                    setText(modifiedString);
                }
                // if text contains NEW_LINE, set max lines to 2
                if (TextUtils.indexOf(modifiedString, NEW_LINE) != -1) {
                    setSingleLine(false);
                    setMaxLines(2);
                } else {
                    setSingleLine(true);
                    setMaxLines(1);
                }
            }
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
    }

    @Override
    public void setTextColor(int color) {
        mTextColor = color;
        mTextColorStateList = null;
        super.setTextColor(getModifiedColor());
    }

    /**
     * Sets text with a start icon for App Archiving.
     * Uses a bolded drawable if text is bolded.
     * @param text
     */
    private void setTextWithArchivingIcon(CharSequence text) {
        var drawableId = R.drawable.cloud_download_24px;
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S
                && getResources().getConfiguration().fontWeightAdjustment >= BOLD_TEXT_ADJUSTMENT) {
            // If System bold text setting is on, then use a bolded icon
            drawableId = R.drawable.cloud_download_semibold_24px;
        }
        setTextWithStartIcon(text, drawableId);
    }

    /**
     * Uses a SpannableString to set text with a Drawable at the start of the TextView
     * @param text text to use for TextView
     * @param drawableId Drawable Resource to use for drawing image at start of text
     */
    @VisibleForTesting
    public void setTextWithStartIcon(CharSequence text, @DrawableRes int drawableId) {
        Drawable drawable = getContext().getDrawable(drawableId);
        if (drawable == null) {
            setText(text);
            Log.w(TAG, "setTextWithStartIcon: start icon Drawable not found from resources"
                    + ", will just set text instead.");
            return;
        }
        drawable.setTint(getCurrentTextColor());
        drawable.setBounds(0, 0, Math.round(getTextSize()), Math.round(getTextSize()));
        ImageSpan imageSpan = new ImageSpan(drawable, ImageSpan.ALIGN_CENTER);
        // First space will be replaced with Drawable, second space is for space before text.
        SpannableString spannable = new SpannableString("  " + text);
        spannable.setSpan(imageSpan, 0, 1, Spannable.SPAN_INCLUSIVE_EXCLUSIVE);
        setText(spannable);
    }

    @Override
    public void setTextColor(ColorStateList colors) {
        if (shouldDrawAppContrastTile()) {
            mTextColor = PillColorProvider.getInstance(
                    getContext()).getAppTitleTextPaint().getColor();
        } else {
            mTextColor = colors.getDefaultColor();
            mTextColorStateList = colors;
        }

        // mTextAlpha could be null if setTextColor is called before BubbleTextView is initialized.
        if (mTextAlpha != null && Float.compare(mTextAlpha.value, 1f) == 0) {
            super.setTextColor(colors);
        } else {
            super.setTextColor(getModifiedColor());
        }
    }

    @Override
    public int getIconHeight() {
        if (mIcon == null) {
            return 0;
        }

        return mIcon.getBounds().height();
    }

    public boolean shouldShowLabel() {
        return mShouldShowLabel;
    }

    public boolean shouldTextBeVisible() {
        // Text should be visible everywhere but the hotseat.
        Object tag = getParent() instanceof FolderIcon ? ((View) getParent()).getTag() : getTag();
        ItemInfo info = tag instanceof ItemInfo ? (ItemInfo) tag : null;
        return info == null || (info.container != LauncherSettings.Favorites.CONTAINER_HOTSEAT
                && info.container != LauncherSettings.Favorites.CONTAINER_HOTSEAT_PREDICTION);
    }

    /**
     * Whether or not an App title contrast tile should be drawn for this element.
     **/
    public boolean shouldDrawAppContrastTile() {
        return mDisplay == DISPLAY_WORKSPACE
                // mTextAlpha could be null if setTextColor is called before BubbleTextView is
                // initialized.
                && (mTextAlpha == null || Float.compare(mTextAlpha.value, 1f) == 0)
                && PillColorProvider.getInstance(getContext()).isMatchaEnabled()
                && enableContrastTiles();
    }

    private int getModifiedColor() {
        if (mTextAlpha != null && mTextAlpha.value == 0f) {
            // Special case to prevent text shadows in high contrast mode
            return Color.TRANSPARENT;
        }
        return setColorAlphaBound(mTextColor, Math.round(Color.alpha(mTextColor)
                * (mTextAlpha != null ? mTextAlpha.value : 1f)));
    }

    public float getTextContainerVisibility() {
        return mTextAlphaMultiPropertyFactory.get(TEXT_ALPHA_INDEX_CONTAINER_VISIBILITY).getValue();
    }

    /**
     * Generate a new string that will support two line text depending on the current string.
     * This method calculates the limited width of a text view and creates a string to fit as
     * many words as it can until the limit is reached. Once the limit is reached, we decide to
     * either return the original title or continue on a new line. How to get the new string is by
     * iterating through the list of break points and determining if the strings between the break
     * points can fit within the line it is in. We will show the modified string if there is enough
     * horizontal and vertical space, otherwise this method will just return the original string.
     * Example assuming each character takes up one spot:
     * title = "Battery Stats", breakpoint = [6], stringPtr = 0, limitedWidth = 7
     * We get the current word -> from sublist(0, breakpoint[i]+1) so sublist (0,7) -> Battery,
     * now stringPtr = 7 then from sublist(7) the current string is " Stats" and the runningWidth
     * at this point exceeds limitedWidth and so we put " Stats" onto the next line (after checking
     * if the first char is a SPACE, we trim to append "Stats". So resulting string would be
     * "Battery\nStats"
     */
    public static CharSequence modifyTitleToSupportMultiLine(int limitedWidth, int limitedHeight,
            CharSequence title, TextPaint paint, IntArray breakPoints, float spacingMultiplier,
            float spacingExtra) {
        // current title is less than the width allowed so we can just skip
        if (title == null || paint.measureText(title, 0, title.length()) <= limitedWidth) {
            return title;
        }
        float currentWordWidth, runningWidth = 0;
        CharSequence currentWord;
        StringBuilder newString = new StringBuilder();
        paint.setLetterSpacing(MIN_LETTER_SPACING);
        int stringPtr = 0;
        for (int i = 0; i < breakPoints.size() + 1; i++) {
            if (i < breakPoints.size()) {
                currentWord = title.subSequence(stringPtr, breakPoints.get(i) + 1);
            } else {
                // last word from recent breakpoint until the end of the string
                currentWord = title.subSequence(stringPtr, title.length());
            }
            currentWordWidth = paint.measureText(currentWord, 0, currentWord.length());
            runningWidth += currentWordWidth;
            if (runningWidth <= limitedWidth) {
                newString.append(currentWord);
            } else {
                if (i != 0) {
                    // If putting word onto a new line, make sure there is no space or new line
                    // character in the beginning of the current word and just put in the rest of
                    // the characters.
                    CharSequence lastCharacters = title.subSequence(stringPtr, title.length());
                    int beginningLetterType =
                            Character.getType(Character.codePointAt(lastCharacters, 0));
                    if (beginningLetterType == Character.SPACE_SEPARATOR
                            || beginningLetterType == Character.LINE_SEPARATOR) {
                        lastCharacters = lastCharacters.length() > 1
                                ? lastCharacters.subSequence(1, lastCharacters.length())
                                : EMPTY;
                    }
                    newString.append(NEW_LINE).append(lastCharacters);
                    StaticLayout staticLayout = new StaticLayout(newString, paint, limitedWidth,
                            ALIGN_NORMAL, spacingMultiplier, spacingExtra, false);
                    if (staticLayout.getHeight() < limitedHeight) {
                        return newString.toString();
                    }
                }
                // if the first words exceeds width, just return as the first line will ellipse
                return title;
            }
            if (i >= breakPoints.size()) {
                // no need to look forward into the string if we've already finished processing
                break;
            }
            stringPtr = breakPoints.get(i) + 1;
        }
        return newString.toString();
    }

    @Override
    public void cancelLongPress() {
        super.cancelLongPress();
        mLongPressHelper.cancelLongPress();
    }

    /** Applies the given progress level to the this icon's progress bar. */
    @Nullable
    private PreloadIconDelegate applyProgressLevel(ItemInfoWithIcon info) {
        int progressLevel = info.getProgressLevel();
        if (progressLevel >= 100) {
            setContentDescription(info.contentDescription != null
                    ? info.contentDescription : "");
        } else if (progressLevel > 0) {
            setDownloadStateContentDescription(info, progressLevel);
        } else {
            setContentDescription(getContext()
                    .getString(R.string.app_waiting_download_title, info.title));
        }
        PreloadIconDelegate pid = extractPreloadDelegate(mIcon);
        if (pid != null) {
            pid.reapplyProgress(info);
        } else {
            setIcon(newPendingIcon(info, getContext(), getIconCreationFlagsForInfo(info)));
            pid = extractPreloadDelegate(mIcon);
        }
        return pid;
    }

    public void applyDotState(ItemInfo itemInfo, boolean animate) {
        if (mIcon != null) {
            boolean wasDotted = mDotInfo != null;
            mDotInfo = mActivity.getDotInfoForItem(itemInfo);
            boolean isDotted = mDotInfo != null;
            float newDotScale = isDotted ? 1f : 0;
            if (wasDotted || isDotted) {
                // Animate when a dot is first added or when it is removed.
                if (animate && (wasDotted ^ isDotted) && isShown()) {
                    animateDotScale(newDotScale);
                } else {
                    cancelDotScaleAnim();
                    mDotParams.scale = newDotScale;
                    invalidate();
                }
            }
            if (!TextUtils.isEmpty(itemInfo.contentDescription)) {
                if (itemInfo.isDisabled()) {
                    setContentDescription(getContext().getString(R.string.disabled_app_label,
                            itemInfo.contentDescription));
                } else if (itemInfo instanceof WorkspaceItemInfo wai && wai.isArchived()) {
                    setContentDescription(
                            getContext().getString(R.string.app_archived_title, itemInfo.title));
                } else if (hasDot()) {
                    int count = mDotInfo.getNotificationCount();
                    setContentDescription(
                            getAppLabelPluralString(itemInfo.contentDescription.toString(), count));
                } else {
                    setContentDescription(itemInfo.contentDescription);
                }
            }
        }
    }

    private void setDownloadStateContentDescription(ItemInfoWithIcon info, int progressLevel) {
        if ((info.runtimeStatusFlags & ItemInfoWithIcon.FLAG_ARCHIVED) != 0
                && progressLevel == 0) {
            if (info.shouldShowPendingIcon()) {
                // Tell user that download is pending and not to tap to download again.
                setContentDescription(getContext().getString(
                        R.string.app_waiting_download_title, info.title));
            } else {
                setContentDescription(getContext().getString(
                        R.string.app_archived_title, info.title));
            }
        } else if ((info.runtimeStatusFlags & FLAG_SHOW_DOWNLOAD_PROGRESS_MASK)
                != 0) {
            String percentageString = NumberFormat.getPercentInstance()
                    .format(progressLevel * 0.01);
            if ((info.runtimeStatusFlags & FLAG_INSTALL_SESSION_ACTIVE) != 0) {
                setContentDescription(getContext()
                        .getString(
                                R.string.app_installing_title, info.title, percentageString));
            } else if ((info.runtimeStatusFlags
                    & FLAG_INCREMENTAL_DOWNLOAD_ACTIVE) != 0) {
                setContentDescription(getContext()
                        .getString(
                                R.string.app_downloading_title, info.title, percentageString));
            }
        }
    }

    /**
     * Sets the icon for this view based on the layout direction.
     */
    protected void setIcon(FastBitmapDrawable icon) {
        if (mIsIconVisible) {
            applyCompoundDrawables(icon);
        }
        mIcon = icon;
        if (mIcon != null) {
            mIcon.setVisible(getWindowVisibility() == VISIBLE && isShown(), false);
            mIcon.setHoverScaleEnabledForDisplay(mDisplay != DISPLAY_TASKBAR);
        }
    }

    @Override
    public void setIconVisible(boolean visible) {
        mIsIconVisible = visible;
        if (!mIsIconVisible) {
            resetIconScale();
        }
        Drawable icon = getIconOrTransparentColor();
        applyCompoundDrawables(icon);
    }

    private Drawable getIconOrTransparentColor() {
        return mIsIconVisible ? mIcon : new ColorDrawable(Color.TRANSPARENT);
    }

    /** Sets the icon visual state to disabled or not. */
    public void setIconDisabled(boolean isDisabled) {
        if (mIcon != null) {
            mIcon.setDisabled(isDisabled);
        }
    }

    protected void applyCompoundDrawables(Drawable icon) {
        if (icon == null) {
            // Icon can be null when we use the BubbleTextView for text only.
            return;
        }

        // If we had already set an icon before, disable relayout as the icon size is the
        // same as before.
        mDisableRelayout = mIcon != null;

        icon.setBounds(0, 0, mIconSize, mIconSize);

        updateIcon(icon);

        // If the current icon is a placeholder color, animate its update.
        if (mIcon != null
                && (mIcon.getDelegate() instanceof PlaceHolderDrawableDelegate delegate)
                && mHighResUpdateInProgress) {
            delegate.animateIconUpdate(icon);
        }

        mDisableRelayout = false;
    }

    @Override
    public void requestLayout() {
        if (!mDisableRelayout) {
            super.requestLayout();
        }
    }

    /**
     * Applies the item info if it is same as what the view is pointing to currently.
     */
    @Override
    public void reapplyItemInfo(ItemInfoWithIcon info) {
        if (getTag() == info) {
            mIconLoadRequest = null;
            mDisableRelayout = true;
            mHighResUpdateInProgress = true;

            // Optimization: Starting in N, pre-uploads the bitmap to RenderThread.
            info.bitmap.icon.prepareToDraw();

            if (info instanceof AppInfo) {
                applyFromApplicationInfo((AppInfo) info);
            } else if (info instanceof WorkspaceItemInfo) {
                applyFromWorkspaceItem((WorkspaceItemInfo) info);
            } else if (info != null) {
                applyFromItemInfoWithIcon(info);
            }

            mDisableRelayout = false;
            mHighResUpdateInProgress = false;
        }
    }

    /**
     * Verifies that the current icon is high-res otherwise posts a request to load the icon.
     */
    public void verifyHighRes() {
        CacheLookupFlag expectedFlag = DEFAULT_LOOKUP_FLAG.withThemeIcon(shouldUseTheme());
        if (getTag() instanceof ItemInfoWithIcon info && !mHighResUpdateInProgress
                && info.getMatchingLookupFlag().isVisuallyLessThan(expectedFlag)) {
            if (mIconLoadRequest != null) {
                mIconLoadRequest.cancel();
            }
            mIconLoadRequest = LauncherAppState.getInstance(getContext()).getIconCache()
                    .updateIconInBackground(getContext().getMainExecutor(), BubbleTextView.this,
                            info, expectedFlag);
        }
    }

    public int getIconSize() {
        return mIconSize;
    }

    public boolean isDisplaySearchResult() {
        return mDisplay == DISPLAY_SEARCH_RESULT
                || mDisplay == DISPLAY_SEARCH_RESULT_SMALL
                || mDisplay == DISPLAY_SEARCH_RESULT_APP_ROW;
    }

    public int getIconDisplay() {
        return mDisplay;
    }

    @Override
    public MultiTranslateDelegate getTranslateDelegate() {
        return mTranslateDelegate;
    }

    @Override
    public void setReorderBounceScale(float scale) {
        mScaleForReorderBounce = scale;
        super.setScaleX(scale);
        super.setScaleY(scale);
    }

    @Override
    public float getReorderBounceScale() {
        return mScaleForReorderBounce;
    }

    @Override
    public int getViewType() {
        return DRAGGABLE_ICON;
    }

    @Override
    public void getWorkspaceVisualDragBounds(Rect bounds) {
        if (isMultiSpan()) {
            bounds.set(getMultiSpanBackgroundBounds());
            return;
        }
        getIconBounds(mIconSize, bounds);
    }

    public void getSourceVisualDragBounds(Rect bounds) {
        if (isMultiSpan()) {
            bounds.set(getMultiSpanBackgroundBounds());
            return;
        }
        getIconBounds(mIconSize, bounds);
    }

    @Override
    public SafeCloseable prepareDrawDragView() {
        resetIconScale();
        setForceHideDot(true);
        mIsDrawingDragView = true;
        return () -> mIsDrawingDragView = false;
    }

    private void resetIconScale() {
        if (mIcon != null) {
            mIcon.resetScale();
        }
        resetSuperIconPressState();
    }

    private void updateIcon(Drawable newIcon) {
        if (mLayoutHorizontal) {
            setCompoundDrawablesRelative(newIcon, null, null, null);
        } else {
            setCompoundDrawables(null, newIcon, null, null);
        }
    }

    private String getAppLabelPluralString(String appName, int notificationCount) {
        MessageFormat icuCountFormat = new MessageFormat(
                getResources().getString(R.string.dotted_app_label),
                Locale.getDefault());
        HashMap<String, Object> args = new HashMap();
        args.put("app_name", appName);
        args.put("count", notificationCount);
        return icuCountFormat.format(args);
    }

    /**
     * Starts a long press action and returns the corresponding pre-drag condition
     */
    public PreDragCondition startLongPressAction(PopupController<?> popupController) {
        Popup popup = popupController.show(this);
        return popup != null ? popup.createPreDragCondition() : null;
    }

    /**
     * Triggers showing the options popup menu for this icon.
     * Subclasses can override this to provide custom popup menu behavior.
     * @return the {@link OptionsPopupView} that was shown, or null if no popup was shown.
     */
    @Nullable
    public OptionsPopupView<?> showPopup() {
        return null;
    }

    /**
     * Returns true if the view can show long-press popup
     */
    public boolean canShowLongPressPopup() {
        return getTag() instanceof ItemInfo && ShortcutUtil.supportsShortcuts((ItemInfo) getTag());
    }
}
