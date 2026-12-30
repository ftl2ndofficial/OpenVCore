package vcore.gui.clickui;

import com.google.common.collect.Lists;
import com.mojang.blaze3d.vertex.PoseStack;
import java.awt.Color;
import java.util.List;
import java.util.Objects;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;
import vcore.core.Managers;
import vcore.core.manager.client.ModuleManager;
import vcore.features.hud.HudElement;
import vcore.features.modules.Module;
import vcore.features.modules.render.HudEditor;
import vcore.gui.clickui.impl.SearchBar;
import vcore.gui.clickui.impl.ThemeSelector;
import vcore.gui.font.FontRenderer;
import vcore.gui.font.FontRenderers;
import vcore.utility.render.Render2DEngine;
import vcore.utility.render.RenderSystem;
import vcore.utility.render.animation.advanced.Easing;
import vcore.utility.render.shaders.BlurProgram;

public class ClickGUI extends Screen {
   public static List<AbstractCategory> windows;
   public static boolean anyHovered;
   public static boolean close = false;
   public static boolean imageDirection;
   private final SearchBar searchBar = new SearchBar();
   private final ThemeSelector themeSelector = new ThemeSelector();
   private float managerBtnX;
   private float managerBtnY;
   private float managerBtnSize;
   public static String currentDescription = "";
   public static boolean descriptionActive;
   private static final int OPEN_ANIMATION_MS = 460;
   private static final long MAX_OPEN_FRAME_TIME_MS = 22L;
   private static final float CATEGORY_GROUP_DELAY_STEP = 0.14F;
   private static final int PANEL_WIDTH = 125;
   private static final float PANEL_HEIGHT = Category.PANEL_HEIGHT;
   private static final int PANEL_MARGIN = 8;
   private static final float TOP_OFFSET = 90.0F;
   private static final float BOTTOM_OFFSET = 60.0F;
   private static final float HINT_MARGIN = 8.0F;
   private static final float HINT_LINE_GAP = 2.0F;
   private static final float HINT_OUTLINE_OFFSET = 0.45F;
   private static final float MIN_GUI_SCALE = 0.2F;
   private static final float MAX_GUI_SCALE = 1.2F;
   private static final float TARGET_GAME_GUI_SCALE = 2.5F;
   private float openProgress;
   private long lastOpenFrameTimeMs;
   private float currentGuiScale = 1.0F;
   private float layoutWidth;
   private float layoutHeight;
   private float panelTop;
   private static ClickGUI INSTANCE = new ClickGUI();
   private static List<String> cachedInteractionHints;

   public ClickGUI() {
      super(Component.nullToEmpty("NewClickGUI"));
      windows = Lists.newArrayList();
      this.setInstance();
   }

   public static ClickGUI getInstance() {
      if (INSTANCE == null) {
         INSTANCE = new ClickGUI();
      }

      imageDirection = true;
      return INSTANCE;
   }

   public static ClickGUI getClickGui() {
      return getInstance();
   }

   public SearchBar getSearchBar() {
      return this.searchBar;
   }

   public ThemeSelector getThemeSelector() {
      return this.themeSelector;
   }

   public static void closeModuleSettingsExcept(ModuleButton openButton) {
      if (windows != null) {
         for (AbstractCategory window : windows) {
            if (window instanceof Category category) {
               category.closeModuleSettingsExcept(openButton);
            }
         }
      }
   }

   private void setInstance() {
      INSTANCE = this;
   }

   @Override
   public void added() {
      this.prepareOpen();
   }

   @Override
   protected void init() {
      this.prepareWindows();
      this.layoutWindowsAtRest();
      this.syncWindowState();
   }

   @Override
   public boolean isPauseScreen() {
      return false;
   }

   @Override
   public void tick() {
      windows.forEach(AbstractCategory::tick);
      this.searchBar.tick();
      this.themeSelector.tick();
   }

   @Override
   public void renderBackground(GuiGraphics context, int mouseX, int mouseY, float delta) {
      if (Module.fullNullCheck()) {
         super.renderBackground(context, mouseX, mouseY, delta);
      }
   }

   @Override
   public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
      if (!Render2DEngine.renderingPostGui) {
         return;
      }

      this.updateOpenAnimation();
      if (!Module.fullNullCheck() && ModuleManager.clickGui.blur.getValue()) {
         Module.mc.gameRenderer.processBlurEffect();
         com.mojang.blaze3d.vertex.BufferUploader.invalidateCommandEncoder();
         BlurProgram.beginFrame();
      }

      anyHovered = false;
      descriptionActive = false;
      currentDescription = "";

      float anim = this.getOpenProgress();
      float rawAnim = this.getRawOpenProgress();
      int scaledMouseX = this.toLayout(mouseX);
      int scaledMouseY = this.toLayout(mouseY);
      context.pose().pushMatrix();
      try {
         context.pose().scale(this.currentGuiScale, this.currentGuiScale);
         this.renderLayout(context, scaledMouseX, scaledMouseY, delta, anim, rawAnim);
      } finally {
         context.pose().popMatrix();
         Render2DEngine.setGlobalAlpha(1.0F);
         RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
      }

      if (!HudElement.anyHovered && !anyHovered && GLFW.glfwGetPlatform() != 393219) {
         Render2DEngine.setCursor(221185);
      }
   }

   private void renderLayout(GuiGraphics context, int scaledMouseX, int scaledMouseY, float delta, float anim, float rawAnim) {
      for (AbstractCategory w : windows) {
         float progress = this.getCategoryOpenProgress(rawAnim, w.getName());
         w.setY(this.panelTop - TOP_OFFSET * (1.0F - progress));
         if (progress > 0.0F) {
            float alpha = Mth.clamp(progress, 0.0F, 1.0F);
            Render2DEngine.setGlobalAlpha(alpha);
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, alpha);
            w.render(context, scaledMouseX, scaledMouseY, delta);
            Render2DEngine.setGlobalAlpha(1.0F);
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
         }
      }

      Render2DEngine.setGlobalAlpha(anim);
      RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, anim);
      this.renderBottomBar(context, scaledMouseX, scaledMouseY, delta, anim);
      Render2DEngine.setGlobalAlpha(1.0F);
      RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
      this.renderInteractionHints(Render2DEngine.toPoseStack(context.pose()));
      boolean fullyOpen = anim >= 0.999F && imageDirection;
      if (fullyOpen && descriptionActive && !Objects.equals(currentDescription, "")) {
         float paddingX = 8.0F;
         float paddingY = 4.0F;
         float textWidth = FontRenderers.sf_medium.getStringWidth(currentDescription);
         float textHeight = FontRenderers.sf_medium.getFontHeight(currentDescription);
         float descWidth = Math.max(60.0F, textWidth + paddingX * 2.0F);
         float descHeight = textHeight + paddingY * 2.0F;
         float descY = this.panelTop - descHeight - 10.0F;
         float descX = (this.layoutWidth - descWidth) / 2.0F;
         float textY = descY + (descHeight - textHeight) / 2.0F + 3.0F;
         Color bg = new Color(25, 25, 28, 200);
         Render2DEngine.drawClickGuiRound(Render2DEngine.toPoseStack(context.pose()), descX, descY, descWidth, descHeight, descHeight / 2.0F, bg);
         FontRenderers.sf_medium.drawCenteredString(context.pose(), currentDescription, descX + descWidth / 2.0F, textY, Color.WHITE.getRGB());
      }
   }

   @Override
   public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
      int scaledMouseX = this.toLayout(mouseX);
      int scaledMouseY = this.toLayout(mouseY);
      for (AbstractCategory window : windows) {
         if (Render2DEngine.isHovered(scaledMouseX, scaledMouseY, window.getX(), window.getY(), window.getWidth(), window.getHeight())) {
            window.setModuleOffset((float)(verticalAmount * 15.0), scaledMouseX, scaledMouseY);
            return true;
         }
      }
      return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
   }

   @Override
   public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
      int mouseX = this.toLayout(event.x());
      int mouseY = this.toLayout(event.y());
      int button = event.button();
      if (Render2DEngine.isHovered(mouseX, mouseY, this.managerBtnX, this.managerBtnY, this.managerBtnSize, this.managerBtnSize) && button == 0) {
         Module.mc.setScreen(new ManagerScreen(this));
         return true;
      } else {
         this.searchBar.mouseClicked(mouseX, mouseY, button);
         this.themeSelector.mouseClicked(mouseX, mouseY, button);
         windows.forEach(w -> {
            w.mouseClicked(mouseX, mouseY, button);
            windows.forEach(w1 -> {
               if (w.dragging && w != w1) {
                  w1.dragging = false;
               }
            });
         });
         return super.mouseClicked(event, doubleClick);
      }
   }

   @Override
   public boolean mouseReleased(MouseButtonEvent event) {
      int mouseX = this.toLayout(event.x());
      int mouseY = this.toLayout(event.y());
      int button = event.button();
      this.searchBar.mouseReleased(mouseX, mouseY, button);
      this.themeSelector.mouseReleased(mouseX, mouseY, button);
      windows.forEach(w -> w.mouseReleased(mouseX, mouseY, button));
      return super.mouseReleased(event);
   }

   private void renderBottomBar(GuiGraphics context, int mouseX, int mouseY, float delta, float anim) {
      float searchWidth = Math.min(180.0F, this.layoutWidth - 40.0F);
      float searchHeight = 20.0F;
      float searchMarginBottom = 10.0F;
      float themeButtonSize = 16.0F;
      float gap = 5.0F;
      float themeHeight = 16.0F;
      float themeMarginBottom = 40.0F;
      float searchX = (this.layoutWidth - searchWidth) / 2.0F;
      float searchY = this.panelTop + PANEL_HEIGHT + searchMarginBottom;
      float buttonX = searchX + searchWidth + gap;
      float buttonY = searchY + (searchHeight - themeButtonSize) / 2.0F;
      float themeWidth = searchWidth;
      float paletteX = searchX;
      float paletteY = this.panelTop + PANEL_HEIGHT + themeMarginBottom;
      float bottomOffset = BOTTOM_OFFSET * (1.0F - anim);
      searchY += bottomOffset;
      buttonY += bottomOffset;
      paletteY += bottomOffset;
      this.searchBar.setX(searchX);
      this.searchBar.setY(searchY);
      this.searchBar.setWidth(searchWidth);
      this.searchBar.setHeight(searchHeight);
      this.searchBar.render(context, mouseX, mouseY, delta);
      this.themeSelector.setLayout(buttonX, buttonY, themeButtonSize, paletteX, themeWidth, paletteY, themeHeight);
      this.themeSelector.render(context, mouseX, mouseY, delta);
      this.managerBtnX = buttonX + themeButtonSize + gap;
      this.managerBtnY = buttonY;
      this.managerBtnSize = themeButtonSize;
      boolean managerHovered = Render2DEngine.isHovered(mouseX, mouseY, this.managerBtnX, this.managerBtnY, this.managerBtnSize, this.managerBtnSize);
      int hudAlpha = Math.round(255.0F * HudEditor.getAlpha());
      Color btnBg = Render2DEngine.injectAlpha(new Color(25, 25, 28), hudAlpha);
      Render2DEngine.drawClickGuiRound(
         Render2DEngine.toPoseStack(context.pose()), this.managerBtnX, this.managerBtnY, this.managerBtnSize, this.managerBtnSize, this.managerBtnSize / 4.0F, btnBg
      );
      Color iconCol = Render2DEngine.injectAlpha(Color.WHITE, hudAlpha);
      FontRenderers.sf_bold_mini
         .drawString(
            context.pose(),
            "...",
            this.managerBtnX + this.managerBtnSize / 2.0F - FontRenderers.sf_bold_mini.getStringWidth("...") / 2.0F,
            this.managerBtnY + this.managerBtnSize / 2.0F - FontRenderers.sf_bold_mini.getFontHeight("...") / 2.0F + 1.0F,
            iconCol.getRGB()
         );
      if (managerHovered) {
         anyHovered = true;
      }

      if (this.themeSelector.shouldRenderPalette()) {
         this.themeSelector.renderPalette(context, mouseX, mouseY);
      }
   }

   private void renderInteractionHints(PoseStack matrices) {
      if (Module.mc.getWindow() != null) {
         FontRenderer font = FontRenderers.sf_bold_mini;
         List<String> hints = this.getInteractionHints(font);
         float lineHeight = font.getFontHeight("A") + HINT_LINE_GAP;
         float startY = this.layoutHeight - HINT_MARGIN - lineHeight * hints.size();
         float startX = HINT_MARGIN;
         if (!Module.fullNullCheck()) {
            float hintWidth = font.getStringWidth(hints.getLast());
            float padding = 4.0F;
            Render2DEngine.drawClickGuiRound(matrices, startX - padding, startY - padding,
               hintWidth + padding * 2.0F, lineHeight * hints.size() + padding * 2.0F, 4.0F, new Color(25, 25, 28, 245));
         }

         for (int i = 0; i < hints.size(); i++) {
            this.drawOutlinedHintText(matrices, font, hints.get(i), startX, startY + i * lineHeight);
         }
      }
   }

   private List<String> getInteractionHints(FontRenderer font) {
      if (cachedInteractionHints == null) {
         cachedInteractionHints = List.of(
               "Left Click: Enable/Disable modules",
               "Right Click: Open setting",
               "Mid Click: Change bind",
               "Del + Left Click: Reset modules",
               "Ctrl + F: Search modules"
            )
            .stream()
            .sorted((left, right) -> Float.compare(font.getStringWidth(left), font.getStringWidth(right)))
            .toList();
      }
      return cachedInteractionHints;
   }

   private void drawOutlinedHintText(PoseStack matrices, FontRenderer font, String text, float x, float y) {
      int outlineColor = Render2DEngine.injectAlpha(Color.BLACK, 255).getRGB();
      int fillColor = Render2DEngine.injectAlpha(Color.WHITE, 255).getRGB();
      font.drawString(matrices, text, x - 0.45F, y, outlineColor);
      font.drawString(matrices, text, x + 0.45F, y, outlineColor);
      font.drawString(matrices, text, x, y - 0.45F, outlineColor);
      font.drawString(matrices, text, x, y + 0.45F, outlineColor);
      font.drawString(matrices, text, x, y, fillColor);
   }

   @Override
   public boolean charTyped(CharacterEvent event) {
      char chr = (char)event.codepoint();
      this.searchBar.charTyped(chr, 0);
      windows.forEach(w -> w.charTyped(chr, 0));
      return true;
   }

   @Override
   public boolean keyPressed(KeyEvent event) {
      int keyCode = event.key();
      this.searchBar.keyTyped(keyCode);
      windows.forEach(w -> w.keyTyped(keyCode));
      if (keyCode == 256) {
         imageDirection = false;
         Module.mc.setScreen(null);
         return true;
      } else {
         return super.keyPressed(event);
      }
   }

   private int toLayout(double coordinate) {
      return Mth.floor(coordinate / this.currentGuiScale);
   }

   private float getOpenProgress() {
      return Mth.clamp((float)Easing.EASE_OUT_CIRC.apply(this.openProgress), 0.0F, 1.0F);
   }

   private float getRawOpenProgress() {
      return Mth.clamp(this.openProgress, 0.0F, 1.0F);
   }

   private void resetOpenAnimation() {
      this.openProgress = 0.0F;
      this.lastOpenFrameTimeMs = System.currentTimeMillis();
   }

   private void updateOpenAnimation() {
      long now = System.currentTimeMillis();
      long elapsed = Math.min(Math.max(0L, now - this.lastOpenFrameTimeMs), 22L);
      this.lastOpenFrameTimeMs = now;
      if (!(this.openProgress >= 1.0F)) {
         this.openProgress = Mth.clamp(this.openProgress + (float)elapsed / 460.0F, 0.0F, 1.0F);
      }
   }

   private void prepareOpen() {
      SearchBar.resetState();
      this.prepareWindows();
      this.layoutWindowsAtRest();
      this.syncWindowState();
      this.resetOpenAnimation();
      imageDirection = true;
   }

   private void prepareWindows() {
      List<Module.Category> visibleCategories = Lists.newArrayList(Managers.MODULE.getCategories());
      if (this.shouldRebuildWindows(visibleCategories)) {
         windows.clear();

         for (Module.Category category : visibleCategories) {
            Category window = new Category(category, Managers.MODULE.getModulesByCategory(category), 0.0F, 0.0F, PANEL_WIDTH, PANEL_HEIGHT);
            window.setOpen(true);
            windows.add(window);
         }
      }
   }

   private boolean shouldRebuildWindows(List<Module.Category> visibleCategories) {
      if (windows.size() != visibleCategories.size()) {
         return true;
      }

      for (int i = 0; i < visibleCategories.size(); i++) {
         if (!Objects.equals(windows.get(i).getName(), visibleCategories.get(i).getName())) {
            return true;
         }
      }

      return false;
   }

   private void layoutWindowsAtRest() {
      var screen = Module.mc.getWindow();
      int spacing = PANEL_WIDTH + PANEL_MARGIN;
      int totalWidth = Math.max(1, windows.size()) * spacing - PANEL_MARGIN;
      float preferredScale = TARGET_GAME_GUI_SCALE / Math.max(1.0F, (float)screen.getGuiScale());
      float fitWidth = (screen.getGuiScaledWidth() - 2.0F * PANEL_MARGIN) / totalWidth;
      float fitHeight = (screen.getGuiScaledHeight() - 2.0F * HINT_MARGIN) / (PANEL_HEIGHT + 2.0F * BOTTOM_OFFSET);
      this.currentGuiScale = Mth.clamp(Math.min(preferredScale, Math.min(fitWidth, fitHeight)), MIN_GUI_SCALE, MAX_GUI_SCALE);
      this.layoutWidth = screen.getGuiScaledWidth() / this.currentGuiScale;
      this.layoutHeight = screen.getGuiScaledHeight() / this.currentGuiScale;
      this.panelTop = (this.layoutHeight - PANEL_HEIGHT) / 2.0F;
      float left = (this.layoutWidth - totalWidth) / 2.0F;

      for (AbstractCategory window : windows) {
         window.setX(left);
         window.setY(this.panelTop);
         left += spacing;
      }
   }

   private void syncWindowState() {
      windows.forEach(AbstractCategory::init);
      windows.forEach(w -> {
         if (w instanceof Category category) {
            category.snapButtonOffsets();
         }
      });
   }

   private float getCategoryOpenProgress(float progress, String name) {
      float delay = this.getCategoryGroupDelay(name);
      if (progress <= delay) {
         return 0.0F;
      }

      float delayedProgress = Mth.clamp((progress - delay) / (1.0F - delay), 0.0F, 1.0F);
      return Mth.clamp((float)Easing.EASE_OUT_CIRC.apply(delayedProgress), 0.0F, 1.0F);
   }

   private float getCategoryGroupDelay(String name) {
      if (name == null) {
         return 0.0F;
      } else if ("Movement".equalsIgnoreCase(name) || "Player".equalsIgnoreCase(name)) {
         return 0.14F;
      } else {
         return !"Combat".equalsIgnoreCase(name) && !"Misc".equalsIgnoreCase(name) ? 0.0F : 0.28F;
      }
   }

   public static void requestDescription(String description) {
      currentDescription = description;
      descriptionActive = true;
   }
}
