/*
 * Copyright (C) 2011 The Android Open Source Project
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

import static android.view.View.MeasureSpec.makeMeasureSpec;

import static com.android.launcher3.LauncherAnimUtils.VIEW_TRANSLATE_X;
import static com.android.launcher3.util.MultiTranslateDelegate.INDEX_BUBBLE_ADJUSTMENT_ANIM;

import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewDebug;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.annotation.IntDef;
import androidx.annotation.Nullable;

import com.android.launcher3.ShortcutAndWidgetContainer.TranslationProvider;
import com.android.launcher3.celllayout.CellLayoutLayoutParams;
import com.android.launcher3.dagger.LauncherComponentProvider;
import com.android.launcher3.dragndrop.SystemDragItemInfo;
import com.android.launcher3.graphics.AxBackdropBlurSurface;
import com.android.launcher3.graphics.DockBackgroundStyle;
import com.android.launcher3.homescreenfiles.HomeScreenFilesUtilsKt;
import com.android.launcher3.model.data.ItemInfo;
import com.android.launcher3.model.data.LauncherAppWidgetInfo;
import com.android.launcher3.qsb.OseWidgetManager;
import com.android.launcher3.util.HorizontalInsettableView;
import com.android.launcher3.util.LauncherBindableItemsContainer.ItemOperator;
import com.android.launcher3.util.MultiPropertyFactory;
import com.android.launcher3.util.MultiPropertyFactory.MultiProperty;
import com.android.launcher3.util.MultiTranslateDelegate;
import com.android.launcher3.util.MultiValueAlpha;
import com.android.launcher3.views.ActivityContext;
import com.android.launcher3.widget.PendingAddWidgetInfo;

import java.io.PrintWriter;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

/**
 * View class that represents the bottom row of the home screen.
 */
public class Hotseat extends CellLayout implements Insettable {

    public static final int ALPHA_CHANNEL_TASKBAR_ALIGNMENT = 0;
    public static final int ALPHA_CHANNEL_PREVIEW_RENDERER = 1;
    public static final int ALPHA_CHANNEL_TASKBAR_STASH = 2;
    public static final int ALPHA_CHANNEL_ASSISTANT_VISIBILITY = 3;
    public static final int ALPHA_CHANNEL_CHANNELS_COUNT = 4;

    @Retention(RetentionPolicy.RUNTIME)
    @IntDef({ALPHA_CHANNEL_TASKBAR_ALIGNMENT, ALPHA_CHANNEL_PREVIEW_RENDERER,
            ALPHA_CHANNEL_TASKBAR_STASH, ALPHA_CHANNEL_ASSISTANT_VISIBILITY})
    public @interface HotseatQsbAlphaId {
    }

    public static final int ICONS_TRANSLATION_X_NAV_BAR_ALIGNMENT = 0;
    public static final int ICONS_TRANSLATION_X_CHANNELS_COUNT = 1;

    @Retention(RetentionPolicy.RUNTIME)
    @IntDef({ICONS_TRANSLATION_X_NAV_BAR_ALIGNMENT})
    public @interface IconsTranslationX {
    }

    // Ratio of empty space, qsb should take up to appear visually centered.
    public static final float QSB_CENTER_FACTOR = .325f;
    private static final int BUBBLE_BAR_ADJUSTMENT_ANIMATION_DURATION_MS = 250;

    @ViewDebug.ExportedProperty(category = "launcher")
    private boolean mHasVerticalHotseat;
    private Workspace<?> mWorkspace;
    private boolean mSendTouchToWorkspace;
    private final MultiValueAlpha mIconsAlphaChannels;
    private final @Nullable MultiValueAlpha mQsbAlphaChannels;

    private @Nullable MultiProperty mQsbTranslationX;

    private final MultiPropertyFactory mIconsTranslationXFactory;

    private final @Nullable View mQsb;
    private final Rect mInsets = new Rect();

    private final AxBackdropBlurSurface mDockBlurSurface;
    private final Paint mDockFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF mDockBounds = new RectF();
    private boolean mDockPrefsRegistered;
    private boolean mDockStyleInitialized;
    private boolean mMinimalSearchBar;
    private boolean mSearchBarEnabled;
    private boolean mDockEnabled;
    private boolean mDockBlurred;
    private float mDockRadiusPx;
    private int mDockBlurTintColor;
    private int mDockSolidColor;
    private final LauncherPrefChangeListener mDockPrefListener = key -> {
        refreshDockStyle();
        if (LauncherPrefsExt.DOCK_BG_ENABLED.getSharedPrefKey().equals(key)) {
            setInsets(mInsets);
        }
        invalidate();
    };

    public Hotseat(Context context) {
        this(context, null);
    }

    public Hotseat(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public Hotseat(Context context, AttributeSet attrs, int defStyle) {
        super(context, attrs, defStyle);
        mQsb = LauncherComponentProvider.get(context).getQsbWidgetFactory().createView(this);

        addView(mQsb);
        mIconsAlphaChannels = new MultiValueAlpha(getShortcutsAndWidgets(),
                ALPHA_CHANNEL_CHANNELS_COUNT);
        mIconsAlphaChannels.setUpdateVisibility(true);
        if (mQsb instanceof Reorderable qsbReorderable) {
            mQsbTranslationX = qsbReorderable.getTranslateDelegate()
                    .getTranslationX(MultiTranslateDelegate.INDEX_NAV_BAR_ANIM);
        }
        mIconsTranslationXFactory = new MultiPropertyFactory<>(getShortcutsAndWidgets(),
                VIEW_TRANSLATE_X, ICONS_TRANSLATION_X_CHANNELS_COUNT, Float::sum);
        mQsbAlphaChannels = new MultiValueAlpha(mQsb, ALPHA_CHANNEL_CHANNELS_COUNT);
        mQsbAlphaChannels.setUpdateVisibility(true);
        mDockBlurSurface = new AxBackdropBlurSurface(this, mActivity);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (mDockPrefsRegistered) return;
        LauncherPrefs.get(getContext()).addListener(
                mDockPrefListener,
                LauncherPrefsExt.DOCK_BG_ENABLED,
                LauncherPrefsExt.DOCK_BG_STYLE,
                LauncherPrefsExt.DOCK_BG_COLOR_SOURCE,
                LauncherPrefsExt.DOCK_BG_COLOR,
                LauncherPrefsExt.DOCK_BG_OPACITY,
                LauncherPrefsExt.DOCK_BG_RADIUS);
        mDockPrefsRegistered = true;
        refreshDockStyle();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (mDockPrefsRegistered) {
            LauncherPrefs.get(getContext()).removeListener(
                    mDockPrefListener,
                    LauncherPrefsExt.DOCK_BG_ENABLED,
                    LauncherPrefsExt.DOCK_BG_STYLE,
                    LauncherPrefsExt.DOCK_BG_COLOR_SOURCE,
                    LauncherPrefsExt.DOCK_BG_COLOR,
                    LauncherPrefsExt.DOCK_BG_OPACITY,
                    LauncherPrefsExt.DOCK_BG_RADIUS);
            mDockPrefsRegistered = false;
        }
        mDockBlurSurface.release();
    }

    /** Provides translation X for hotseat icons for the channel. */
    public MultiProperty getIconsTranslationX(@IconsTranslationX int channelId) {
        return mIconsTranslationXFactory.get(channelId);
    }

    /** Provides translation X for hotseat Qsb. */
    @Nullable
    public MultiProperty getQsbTranslationX() {
        return mQsbTranslationX;
    }

    /**
     * Returns orientation specific cell X given invariant order in the hotseat
     */
    public int getCellXFromOrder(int rank) {
        return mHasVerticalHotseat ? 0 : rank;
    }

    /**
     * Returns orientation specific cell Y given invariant order in the hotseat
     */
    public int getCellYFromOrder(int rank) {
        return mHasVerticalHotseat ? (getCountY() - (rank + 1)) : 0;
    }

    boolean isHasVerticalHotseat() {
        return mHasVerticalHotseat;
    }

    /** Returns whether the hotseat is a valid drop target for the specified drag object. */
    public boolean isValidDropTarget(DropTarget.DragObject dragObject) {
        final ShortcutAndWidgetContainer shortcutAndWidgetContainer = getShortcutsAndWidgets();
        return shortcutAndWidgetContainer != null
                && shortcutAndWidgetContainer.getVisibility() == View.VISIBLE
                && isSupportedDrag(dragObject);
    }

    public void resetLayout(boolean hasVerticalHotseat) {
        ActivityContext activityContext = ActivityContext.lookupContext(getContext());
        boolean bubbleBarEnabled = activityContext.isBubbleBarEnabled();
        boolean hasBubbles = activityContext.hasBubbles();
        removeAllViewsInLayout();
        mHasVerticalHotseat = hasVerticalHotseat;
        DeviceProfile dp = mActivity.getDeviceProfile();

        if (bubbleBarEnabled) {
            if (dp.shouldAdjustHotseatForBubbleBar(getContext(), hasBubbles)) {
                getShortcutsAndWidgets().setTranslationProvider(
                        cellX -> dp.getHotseatAdjustedTranslation(getContext(), cellX));
                if (dp.isHotseatQsbEnabled()
                        && dp.getHotseatQsbWidth() > 0
                        && mQsb instanceof HorizontalInsettableView) {
                    HorizontalInsettableView insettableQsb = (HorizontalInsettableView) mQsb;
                    final float insetFraction =
                            (float) dp.getWorkspaceProfile().getIconSizePx()
                                    / dp.getHotseatProfile().getQsbWidth();
                    // post this to the looper so that QSB has a chance to redraw itself, e.g.
                    // after device rotation
                    mQsb.post(() -> insettableQsb.setHorizontalInsets(insetFraction));
                }
            } else {
                getShortcutsAndWidgets().setTranslationProvider(null);
                if (mQsb instanceof HorizontalInsettableView) {
                    ((HorizontalInsettableView) mQsb).setHorizontalInsets(0);
                }
            }
        }

        resetCellSize(dp);
        if (hasVerticalHotseat) {
            setGridSize(1, dp.getHotseatProfile().getNumShownIcons());
        } else {
            setGridSize(dp.getHotseatProfile().getNumShownIcons(), 1);
        }
    }

    /**
     * Adjust the hotseat icons for the bubble bar.
     *
     * <p>When the bubble bar becomes visible, if needed, this method animates the hotseat icons
     * to reduce the spacing between them and make room for the bubble bar. The QSB width is
     * animated as well to align with the hotseat icons.
     *
     * <p>When the bubble bar goes away, any adjustments that were previously made are reversed.
     */
    public void adjustForBubbleBar(boolean isBubbleBarVisible) {
        DeviceProfile dp = mActivity.getDeviceProfile();
        boolean shouldAdjust = isBubbleBarVisible
                && dp.shouldAdjustHotseatOrQsbForBubbleBar(getContext());
        boolean shouldAdjustHotseat = shouldAdjust
                && dp.shouldAlignBubbleBarWithHotseat();
        ShortcutAndWidgetContainer icons = getShortcutsAndWidgets();
        // update the translation provider for future layout passes of hotseat icons.
        if (shouldAdjustHotseat) {
            icons.setTranslationProvider(
                    cellX -> dp.getHotseatAdjustedTranslation(getContext(), cellX));
        } else {
            icons.setTranslationProvider(null);
        }
        AnimatorSet animatorSet = new AnimatorSet();
        for (int i = 0; i < icons.getChildCount(); i++) {
            View child = icons.getChildAt(i);
            if (child.getLayoutParams() instanceof CellLayoutLayoutParams lp) {
                float tx = shouldAdjustHotseat
                        ? dp.getHotseatAdjustedTranslation(getContext(), lp.getCellX()) : 0;
                if (child instanceof Reorderable) {
                    MultiTranslateDelegate mtd = ((Reorderable) child).getTranslateDelegate();
                    animatorSet.play(
                            mtd.getTranslationX(INDEX_BUBBLE_ADJUSTMENT_ANIM).animateToValue(tx));
                } else {
                    animatorSet.play(ObjectAnimator.ofFloat(child, VIEW_TRANSLATE_X, tx));
                }
            }
        }
        //TODO(b/381109832) refactor & simplify adjustment logic
        boolean shouldAdjustQsb =
                dp.isHotseatQsbEnabled()
                        && dp.getHotseatQsbWidth() > 0
                        && (shouldAdjustHotseat
                                || (shouldAdjust && dp.shouldAlignBubbleBarWithQSB()));
        if (mQsb instanceof HorizontalInsettableView horizontalInsettableQsb) {
            final float currentInsetFraction = horizontalInsettableQsb.getHorizontalInsets();
            final float targetInsetFraction = shouldAdjustQsb
                    ? (float) dp.getWorkspaceProfile().getIconSizePx() / dp.getHotseatProfile()
                    .getQsbWidth()
                    : 0;
            ValueAnimator qsbAnimator =
                    ValueAnimator.ofFloat(currentInsetFraction, targetInsetFraction);
            qsbAnimator.addUpdateListener(animation -> {
                float insetFraction = (float) animation.getAnimatedValue();
                horizontalInsettableQsb.setHorizontalInsets(insetFraction);
            });
            animatorSet.play(qsbAnimator);
        }
        animatorSet.setDuration(BUBBLE_BAR_ADJUSTMENT_ANIMATION_DURATION_MS).start();
    }

    @Override
    protected int getTranslationXForCell(int cellX, int cellY) {
        TranslationProvider translationProvider = getShortcutsAndWidgets().getTranslationProvider();
        if (translationProvider == null) return 0;
        return (int) translationProvider.getTranslationX(cellX);
    }

    @Override
    public void setInsets(Rect insets) {
        mInsets.set(insets);
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) getLayoutParams();
        DeviceProfile grid = mActivity.getDeviceProfile();
        grid.updateHotseatQsbEnabled(getContext());
        int extraQsbTopInset = 0;

        if (grid.isVerticalBarLayout()) {
            if (mQsb != null) {
                mQsb.setVisibility(View.GONE);
            }
            lp.height = ViewGroup.LayoutParams.MATCH_PARENT;
            if (grid.isSeascape()) {
                lp.gravity = Gravity.LEFT;
                lp.width = grid.getHotseatProfile().getBarSizePx() + insets.left;
            } else {
                lp.gravity = Gravity.RIGHT;
                lp.width = grid.getHotseatProfile().getBarSizePx() + insets.right;
            }
        } else {
            boolean showQsb = OseWidgetManager.isSearchBarEnabled(getContext());
            if (mQsb != null) {
                mQsb.setVisibility(showQsb ? View.VISIBLE : View.GONE);
            }
            lp.gravity = Gravity.BOTTOM;
            lp.width = ViewGroup.LayoutParams.MATCH_PARENT;
            if (showQsb) {
                extraQsbTopInset = Math.max(0,
                        (grid.getQsbOffsetY() + grid.getHotseatQsbHeight())
                                - grid.getHotseatProfile().getBarSizePx());
            }
            lp.height = grid.getHotseatProfile().getBarSizePx() + extraQsbTopInset;
        }

        Rect padding = grid.getHotseatLayoutPadding(getContext());
        boolean searchEnabled = OseWidgetManager.isSearchBarEnabled(getContext());
        boolean minimal = OseWidgetManager.isMinimalSearchBar(getContext());
        boolean fixedDockLayout = minimal && !grid.isVerticalBarLayout() && !grid.getHotseatProfile().isQsbInline()
                && !grid.getDeviceProperties().getTaskbarConfiguration().isTaskbarPresent();
        int paddingTop;
        if (fixedDockLayout) {
            // Keep the dock icon row anchored to the bottom of the hotseat while the minimal
            // search pill is shown.
            int bottomMargin = grid.getHotseatProfile().getBarBottomSpacePx();
            int cellHeight = grid.getHotseatProfile().getCellHeightPx();
            padding.bottom = bottomMargin;
            padding.top = lp.height - bottomMargin - cellHeight;
            paddingTop = padding.top;
        } else {
            paddingTop = padding.top + extraQsbTopInset;
        }

        setPadding(padding.left, paddingTop, padding.right, padding.bottom);
        setLayoutParams(lp);
        InsettableFrameLayout.dispatchInsets(this, insets);
        mMinimalSearchBar = minimal;
        mSearchBarEnabled = searchEnabled;
    }

    public void refreshQsbLayout() {
        boolean searchEnabled = OseWidgetManager.isSearchBarEnabled(getContext());
        boolean minimal = OseWidgetManager.isMinimalSearchBar(getContext());
        boolean changed = mActivity.getDeviceProfile().updateHotseatQsbEnabled(getContext());
        if (changed || minimal != mMinimalSearchBar || searchEnabled != mSearchBarEnabled) {
            View rootView = mActivity.getRootView();
            if (rootView instanceof LauncherRootView launcherRootView) {
                launcherRootView.dispatchInsets();
            } else {
                setInsets(mInsets);
            }
            mActivity.dispatchDeviceProfileChanged();
        }
        requestLayout();
    }

    public void setWorkspace(Workspace<?> w) {
        mWorkspace = w;
        setCellLayoutContainer(w);
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        // We allow horizontal workspace scrolling from within the Hotseat. We do this by delegating
        // touch intercept the Workspace, and if it intercepts, delegating touch to the Workspace
        // for the remainder of the this input stream.
        int yThreshold = getMeasuredHeight() - getPaddingBottom();
        if (mWorkspace != null && ev.getY() <= yThreshold) {
            mSendTouchToWorkspace = mWorkspace.onInterceptTouchEvent(ev);
            return mSendTouchToWorkspace;
        }
        return false;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        // See comment in #onInterceptTouchEvent
        if (mSendTouchToWorkspace) {
            final int action = event.getAction();
            switch (action & MotionEvent.ACTION_MASK) {
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    mSendTouchToWorkspace = false;
            }
            return mWorkspace.onTouchEvent(event);
        }
        // Always let touch follow through to Workspace.
        return false;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);

        if (mQsb == null || mQsb.getVisibility() == View.GONE) {
            return;
        }

        DeviceProfile dp = mActivity.getDeviceProfile();
        int qsbWidth = dp.isHotseatQsbEnabled() ? dp.getHotseatQsbWidth() : 0;
        int qsbHeight = OseWidgetManager.isMinimalSearchBar(getContext())
                ? getResources().getDimensionPixelSize(R.dimen.qsb_minimal_height)
                : dp.getHotseatQsbHeight();
        if (mQsb != null) {
            mQsb.measure(makeMeasureSpec(qsbWidth, MeasureSpec.EXACTLY),
                    makeMeasureSpec(qsbHeight, MeasureSpec.EXACTLY));
        }
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);

        if (mQsb == null || mQsb.getVisibility() == View.GONE) {
            return;
        }

        int qsbMeasuredWidth = mQsb.getMeasuredWidth();
        int qsbMeasuredHeight = mQsb.getMeasuredHeight();
        if (qsbMeasuredWidth == 0 || qsbMeasuredHeight == 0) {
            mQsb.layout(0, 0, 0, 0);
            updateDockBounds();
            return;
        }
        int left;
        DeviceProfile dp = mActivity.getDeviceProfile();
        if (!dp.getHotseatProfile().isQsbInline() && !dp.isVerticalBarLayout() && !dp.getDeviceProperties().getTaskbarConfiguration().isTaskbarPresent()
                && OseWidgetManager.isMinimalSearchBar(getContext())) {
            ShortcutAndWidgetContainer icons = getShortcutsAndWidgets();
            int iconsTop = icons != null ? icons.getTop() : getPaddingTop();
            int gap = getResources().getDimensionPixelSize(R.dimen.dock_background_pill_gap);
            int verticalInset =
                    getResources().getDimensionPixelSize(R.dimen.dock_background_vertical_inset);
            int lift = getResources().getDimensionPixelSize(R.dimen.qsb_minimal_lift);
            int bottom = iconsTop - gap - verticalInset - lift;
            int top = bottom - qsbMeasuredHeight;
            if (top < 0) {
                top = 0;
                bottom = qsbMeasuredHeight;
            }
            left = (r - l - qsbMeasuredWidth) / 2;
            mQsb.layout(left, top, left + qsbMeasuredWidth, bottom);
            updateDockBounds();
            return;
        }
        if (dp.getHotseatProfile().isQsbInline()) {
            int qsbSpace = dp.getHotseatProfile().getBorderSpace();
            left = Utilities.isRtl(getResources()) ? r - getPaddingRight() + qsbSpace
                    : l + getPaddingLeft() - qsbMeasuredWidth - qsbSpace;
        } else {
            left = (r - l - qsbMeasuredWidth) / 2;
        }
        int right = left + qsbMeasuredWidth;

        int bottom = b - t - dp.getQsbOffsetY();
        int top = bottom - qsbMeasuredHeight;
        mQsb.layout(left, top, right, bottom);
        updateDockBounds();
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        drawDockBackground(canvas);
        super.dispatchDraw(canvas);
    }

    private void drawDockBackground(Canvas canvas) {
        if (!mDockStyleInitialized) {
            refreshDockStyle();
        }
        if (!mDockEnabled) return;
        if (mDockBounds.isEmpty()) return;
        if (mActivity.getDeviceProfile().isVerticalBarLayout()) return;

        float radius = Math.min(
                mDockRadiusPx,
                Math.min(mDockBounds.width(), mDockBounds.height()) / 2f);
        boolean drewBlur = false;
        if (mDockBlurred && mDockBlurSurface.isActive()) {
            drewBlur = mDockBlurSurface.drawRect(canvas,
                    (int) mDockBounds.left,
                    (int) mDockBounds.top,
                    (int) mDockBounds.right,
                    (int) mDockBounds.bottom,
                    radius);
        }
        mDockFillPaint.setColor(drewBlur ? mDockBlurTintColor : mDockSolidColor);
        canvas.drawRoundRect(mDockBounds, radius, radius, mDockFillPaint);
    }

    private void refreshDockStyle() {
        Context context = getContext();
        mDockEnabled = DockBackgroundStyle.isEnabled(context);
        mDockBlurred = DockBackgroundStyle.isBlurred(context);
        mDockRadiusPx = DockBackgroundStyle.cornerRadiusPx(context);
        mDockBlurTintColor = DockBackgroundStyle.blurTintColor(context);
        mDockSolidColor = DockBackgroundStyle.solidColor(context);
        mDockStyleInitialized = true;
    }

    private void updateDockBounds() {
        DeviceProfile dp = mActivity.getDeviceProfile();
        if (dp.isVerticalBarLayout() || !OseWidgetManager.isSearchBarEnabled(getContext())) {
            // Without an active search bar there is no dock surface to draw.
            mDockBounds.setEmpty();
            return;
        }
        ShortcutAndWidgetContainer icons = getShortcutsAndWidgets();
        if (icons == null || icons.getWidth() <= 0 || icons.getHeight() <= 0) {
            mDockBounds.setEmpty();
            return;
        }
        float verticalInset = getResources().getDimension(R.dimen.dock_background_vertical_inset);
        float top;
        float bottom;
        boolean minimal = OseWidgetManager.isMinimalSearchBar(getContext());
        if (minimal) {
            // The minimal pill is drawn as its own capsule above the dock.
            top = icons.getTop() - verticalInset;
            bottom = icons.getBottom() + verticalInset;
        } else if (mQsb != null && mQsb.getVisibility() == View.VISIBLE && mQsb.getHeight() > 0) {
            // Any other search bar is enclosed by the same surface as the dock icons.
            top = Math.min(icons.getTop(), mQsb.getTop()) - verticalInset;
            bottom = Math.max(icons.getBottom(), mQsb.getBottom()) + verticalInset;
        } else {
            top = icons.getTop() - verticalInset;
            bottom = icons.getBottom() + verticalInset;
        }
        top = Math.max(0f, top);
        bottom = Math.min(getHeight(), bottom);

        // Widen the surface just enough that the visible left/right padding matches the visible
        // top/bottom padding, without changing the icon row spacing.
        int iconCount = Math.max(1, dp.getHotseatProfile().getNumShownIcons());
        int iconSize = dp.getWorkspaceIconProfile().getIconSizePx();
        float cellWidth = icons.getWidth() / (float) iconCount;
        float cellPaddingX = Math.max(0f, (cellWidth - iconSize) / 2f);
        float visibleLeft = icons.getLeft() + cellPaddingX;
        float visibleRight = icons.getRight() - cellPaddingX;
        float contentLeft = visibleLeft;
        float contentRight = visibleRight;
        if (!minimal && mQsb != null && mQsb.getVisibility() == View.VISIBLE && mQsb.getHeight() > 0) {
            contentLeft = Math.min(contentLeft, mQsb.getLeft());
            contentRight = Math.max(contentRight, mQsb.getRight());
        }
        float cellPaddingY = Math.max(0f, (dp.getHotseatProfile().getCellHeightPx() - iconSize) / 2f);
        float verticalVisiblePadding = verticalInset + cellPaddingY;
        float leftLimit = contentLeft - verticalVisiblePadding;
        float rightLimit = getWidth() - contentRight - verticalVisiblePadding;
        float outerMargin = Math.max(0f, (leftLimit + rightLimit) / 2f);

        // Keep the horizontal margins fixed so the dock surface doesn't grow/shrink with the
        // search widget or its provider.
        float left = outerMargin;
        float right = getWidth() - outerMargin;
        if (right <= left || bottom <= top) {
            mDockBounds.setEmpty();
        } else {
            mDockBounds.set(left, top, right, bottom);
        }
    }

    /**
     * Sets the alpha value of the specified alpha channel of just our ShortcutAndWidgetContainer.
     */
    public void setIconsAlpha(float alpha, @HotseatQsbAlphaId int channelId) {
        getIconsAlpha(channelId).setValue(alpha);
    }

    /**
     * Sets the alpha value of just our QSB.
     */
    public void setQsbAlpha(float alpha, @HotseatQsbAlphaId int channelId) {
        MultiProperty prop = getQsbAlpha(channelId);
        if (prop != null) {
            prop.setValue(alpha);
        }
    }

    /** Returns the alpha channel for ShortcutAndWidgetContainer */
    public MultiProperty getIconsAlpha(@HotseatQsbAlphaId int channelId) {
        return mIconsAlphaChannels.get(channelId);
    }

    /** Returns the alpha channel for Qsb, or null if QSB is not present */
    @Nullable
    public MultiProperty getQsbAlpha(@HotseatQsbAlphaId int channelId) {
        return mQsbAlphaChannels != null ? mQsbAlphaChannels.get(channelId) : null;
    }

    /**
     * Returns the QSB inside hotseat, or null if QSB is not enabled.
     */
    @Nullable
    public View getQsb() {
        return mQsb;
    }

    @Nullable
    @Override
    public View mapOverItems(ItemOperator op) {
        if (mQsb != null && mQsb.getVisibility() != View.GONE
                && mQsb.getTag() instanceof ItemInfo info
                && op.evaluate(info, mQsb)) {
            return mQsb;
        }
        return super.mapOverItems(op);
    }

    /** Dumps the Hotseat internal state */
    public void dump(String prefix, PrintWriter writer) {
        writer.println(prefix + "Hotseat:");
        mIconsAlphaChannels.dump(
                prefix + "\t",
                writer,
                "mIconsAlphaChannels",
                "ALPHA_CHANNEL_TASKBAR_ALIGNMENT",
                "ALPHA_CHANNEL_PREVIEW_RENDERER",
                "ALPHA_CHANNEL_TASKBAR_STASH");
        if (mQsbAlphaChannels != null) {
            mQsbAlphaChannels.dump(
                    prefix + "\t",
                    writer,
                    "mQsbAlphaChannels",
                    "ALPHA_CHANNEL_TASKBAR_ALIGNMENT",
                    "ALPHA_CHANNEL_PREVIEW_RENDERER",
                    "ALPHA_CHANNEL_TASKBAR_STASH"
            );
        }
    }

    // TODO(b/479881252): Determine whether it still makes sense to disallow all instances of
    //  `SystemDragItemInfo` once `SystemDragController` is supported in all `ActivityContext`s. The
    //  current assumption is that `SystemDragItemInfo` indicates files dragged from another app.
    private boolean isSupportedDrag(DropTarget.DragObject d) {
        return !(HomeScreenFilesUtilsKt.isFileSystemItem(d.dragInfo)
                || d.dragInfo instanceof LauncherAppWidgetInfo
                || d.dragInfo instanceof PendingAddWidgetInfo
                || d.dragInfo instanceof SystemDragItemInfo);
    }

}
