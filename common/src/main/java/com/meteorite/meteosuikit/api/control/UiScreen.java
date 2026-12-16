package com.meteorite.meteosuikit.api.control;

import com.meteorite.meteosuikit.api.input.UiInputContext;
import com.meteorite.meteosuikit.api.input.UiInputRouter;
import com.meteorite.meteosuikit.api.input.UiInputScope;
import com.meteorite.meteosuikit.internal.control.UiRootSession;
import com.meteorite.meteosuikit.api.geometry.UiViewport;
import com.meteorite.meteosuikit.api.layout.UiLayoutSource;
import com.meteorite.meteosuikit.api.layout.UiLayoutNode;
import com.meteorite.meteosuikit.api.input.UiPointerHit;
import com.mojang.blaze3d.platform.Window;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.GuiGraphics;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import net.minecraft.Util;
import net.minecraft.network.chat.Component;

/**
 * 原版 Screen 的 kit 接入：统一事件桥接、作用域刷新和卸载；内容与模态优先级由根选择。
 * resize 沿用原版 init，控件由子类稳定持有；removed 结束捕获并释放根拥有的资源，再次打开可重新使用。
 */
public abstract class UiScreen extends Screen implements UiLayoutSource {
    private @Nullable UiViewport frameViewport;
    private @Nullable UiModalStack modalStack;
    private boolean removing;
    private final UiInputRouter input = new UiInputRouter();
    private final UiRootSession session = new UiRootSession(input, new UiScreenBridge.Host() {
        @Override public UiInputScope inputScope() { return activeInputScope(); }
        @Override public UiViewport viewport() { return UiScreen.this.viewport(); }
        @Override public void prepareUi() {
            UiScreen.this.prepareUi();
            if (modalStack != null) modalStack.prepareUi();
        }
        @Override public void layoutUi() {
            UiScreen.this.layoutUi();
            if (modalStack != null) {
                UiViewport viewport = viewport();
                modalStack.setBounds(0, 0, viewport.logicalWidth(), viewport.logicalHeight());
            }
        }
        @Override public void advanceUiFrame() {
            UiScreen.this.advanceUiFrame();
            if (modalStack != null) modalStack.tick();
        }
        @Override public void invalidateUiResources() { UiScreen.this.invalidateUiResources(); }
    });

    /** 创建原版屏幕，标题由宿主本地化。 */
    protected UiScreen(Component title) { super(title); }
    /** 最小画布宽度；不足时根统一缩放，默认保留自然 GUI 空间。 */
    protected int minimumUiWidth() { return 1; }
    /** 最小画布高度；与宽度共同确定 framebuffer 像素倍率。 */
    protected int minimumUiHeight() { return 1; }
    /** 始终按原版当前尺寸计算，首次 init 与 resize 无需等待绘制。 */
    public final UiViewport viewport() {
        if (frameViewport != null) return frameViewport;
        Window window = minecraft.getWindow();
        return UiViewport.fit(window.getWidth(), window.getHeight(), window.getGuiScale(),
                minimumUiWidth(), minimumUiHeight());
    }

    /** 本次打开或尺寸重建后已完成准备、布局与选域，卸载期间及卸载后返回 false。 */
    public final boolean hasCommittedLayout() {
        return !removing && session.hasCommittedLayout();
    }

    /**
     * 在已提交的活动层查询原版 GUI 坐标。未就绪或没有命中时返回 null。
     * 根不会触发宿主准备、导航或焦点更新。自定义 hitTest 仍可按需同步自身的局部投影。
     */
    public final @Nullable UiPointerHit inspectPointerHit(double guiX, double guiY) {
        if (!hasCommittedLayout()) {
            return null;
        }
        UiViewport viewport = viewport();
        return activeInputScope().content().hitTest(viewport.toLogical(guiX), viewport.toLogical(guiY));
    }

    @Override public void resize(@NotNull Minecraft minecraft, int width, int height) {
        session.invalidateLayout();
        super.resize(minecraft, width, height);
    }

    /** 只读当前活动输入层；调用方在实际绘制后读取，不触发业务准备。 */
    @Override public final List<UiLayoutNode> layoutNodes() {
        if (!hasCommittedLayout() || !(activeInputScope().content() instanceof UiLayoutSource source)) {
            return List.of();
        }
        UiViewport viewport = viewport();
        return source.layoutNodes().stream().map(node -> node.projected(viewport)).toList();
    }

    /** 唯一业务键、裁剪资格与真实 hitTest 共同确认点击点；无副作用。 */
    public final boolean isLayoutTarget(String key, double x, double y) {
        if (key.isEmpty()) return false;
        List<UiLayoutNode> matches = new ArrayList<>();
        collectLayoutMatches(layoutNodes(), key, matches);
        if (matches.size() != 1) return false;
        UiLayoutNode node = matches.getFirst();
        if (!node.enabled() || !node.visible() || node.target() == null || !node.visibleRect().contains(x, y)) return false;
        UiPointerHit hit = inspectPointerHit(x, y);
        return hit != null && hit.owns(node.target());
    }

    private static void collectLayoutMatches(List<UiLayoutNode> nodes, String key, List<UiLayoutNode> matches) {
        for (UiLayoutNode node : nodes) {
            if (key.equals(node.key())) matches.add(node);
            collectLayoutMatches(node.children(), key, matches);
        }
    }
    /** 选出当前页或最上层模态的作用域。 */
    protected abstract UiInputScope inputScope();
    /**
     * 接入模态栈的准备、布局、帧推进和卸载。栈顶接管输入，子类负责在底层界面之后绘制模态。
     */
    protected final void installModalStack(UiModalStack modals) {
        Objects.requireNonNull(modals, "modals");
        UiModalStack previous = modalStack;
        if (previous == modals) return;
        if (previous != null) previous.setOnScopeChanged(() -> { });
        modalStack = modals;
        modals.setOnScopeChanged(this::refreshUiState);
        if (previous != null || !modals.isEmpty()) refreshUiState();
    }

    /** 已安装的模态栈有弹窗时返回 true。 */
    protected final boolean hasActiveModal() {
        return modalStack != null && !modalStack.isEmpty();
    }

    /** 返回当前输入层。已安装的模态栈顶优先于页面自有作用域。 */
    public final UiInputScope activeInputScope() {
        return hasActiveModal() ? modalStack.top().inputScope() : inputScope();
    }

    /** 业务路由可共享本根的唯一输入路由器。 */
    protected final UiInputRouter inputRouter() { return input; }
    /** 输入派发已结束，在下一次布局和命中前应用根拥有的待发布状态。 */
    protected void prepareUi() { }
    /** 每个绘制帧只推进一次动画；事件触发的准备和布局不调用。 */
    protected void advanceUiFrame() { }
    /** 内容布局钩子；稳定控件只更新几何，事件与绘制读取同一布局。 */
    protected void layoutUi() { }
    /** 以与输入命中相同精度的逻辑指针坐标绘制已准备的内容。 */
    protected abstract void renderUi(GuiGraphics graphics, double x, double y, float delta);
    /** 在逻辑缩放之前处理需要原版 GUI 坐标的背景。 */
    protected void renderGuiBackground(GuiGraphics graphics, int x, int y, float delta) { }
    /** 原版绘制入口统一准备，子类无需记忆调用顺序。 */
    @Override public final void render(@NotNull GuiGraphics graphics, int x, int y, float delta) {
        UiViewport viewport = viewport();
        frameViewport = viewport;
        try {
            if (!session.beginFrame(Util.getMillis())) return;
            renderGuiBackground(graphics, x, y, delta);
            graphics.pose().pushPose();
            try {
                graphics.pose().scale((float) viewport.scale(), (float) viewport.scale(), 1);
                renderUi(graphics, viewport.toLogical(x), viewport.toLogical(y), delta);
            } finally {
                graphics.pose().popPose();
            }
        } finally {
            frameViewport = null;
        }
    }
    /** 结构或覆盖面回调后立即应用宿主的选择，旧事件由路由版本失效。 */
    protected final void refreshUiState() {
        if (!removing) session.selectScope();
    }
    /** 原版资源重载后使根拥有的资源和文本缓存失效。 */
    protected void invalidateUiResources() { }
    /** removed 时释放根拥有的资源；可重复调用。 */
    protected void releaseUiResources() { }
    @Override public boolean mouseClicked(double x, double y, int button) {
        UiInputContext context = session.pointer(x, y, button);
        return session.dispatch(() -> input.mousePressed(context));
    }
    @Override public boolean mouseReleased(double x, double y, int button) {
        UiInputContext context = session.pointer(x, y, button);
        return session.dispatch(() -> input.mouseReleased(context));
    }
    @Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        var pointer = session.preparePointer(x, y, button, null);
        UiViewport viewport = pointer.viewport();
        return session.dispatch(() -> input.mouseDragged(pointer.context(), viewport.toLogical(dx), viewport.toLogical(dy)));
    }
    @Override public boolean mouseScrolled(double x, double y, double sx, double sy) {
        UiInputContext context = session.pointer(x, y, -1);
        return session.dispatch(() -> input.mouseScrolled(context, sx, sy));
    }
    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        session.prepare();
        return session.dispatch(() -> input.keyPressed(key, scan, modifiers));
    }
    @Override public boolean keyReleased(int key, int scan, int modifiers) {
        session.prepare();
        return session.dispatch(() -> input.keyReleased(key, scan, modifiers));
    }
    @Override public boolean charTyped(char value, int modifiers) {
        session.prepare();
        return session.dispatch(() -> input.charTyped(value, modifiers));
    }
    @Override public void removed() {
        removing = true;
        try {
            session.close();
            input.close();
            if (modalStack != null) modalStack.clear();
        } finally {
            try { releaseUiResources(); }
            finally {
                removing = false;
                super.removed();
            }
        }
    }
}
