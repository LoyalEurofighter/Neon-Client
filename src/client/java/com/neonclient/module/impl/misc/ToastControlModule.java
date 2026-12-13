package com.neonclient.module.impl.misc;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.ToastAddEvent;
import com.neonclient.mixin.client.AdvancementToastAccessor;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.util.ChatUtils;
import net.minecraft.advancement.AdvancementEntry;
import net.minecraft.client.toast.AdvancementToast;
import net.minecraft.client.toast.RecipeToast;
import net.minecraft.client.toast.SystemToast;
import net.minecraft.client.toast.Toast;
import net.minecraft.client.toast.TutorialToast;

/** Feature #17: Selective blocker and chat-redirect filter for annoying vanilla toasts. */
public class ToastControlModule extends Module {
    public final BooleanSetting blockRecipes = addSetting(
            new BooleanSetting("BlockRecipes", "Suppress recipe unlock popups", true)
    );
    public final BooleanSetting blockTutorials = addSetting(
            new BooleanSetting("BlockTutorials", "Suppress tutorial hint toasts", true)
    );
    public final BooleanSetting blockAdvancements = addSetting(
            new BooleanSetting("BlockAdvancements", "Suppress advancement popup banners", false)
    );
    public final BooleanSetting blockSystem = addSetting(
            new BooleanSetting("BlockSystem", "Suppress system toasts", false)
    );
    public final BooleanSetting blockAll = addSetting(
            new BooleanSetting("BlockAll", "Suppress all vanilla/mod toasts", false)
    );
    public final BooleanSetting chatRedirect = addSetting(
            new BooleanSetting("ChatRedirect", "Print blocked advancement titles into local chat instead", true)
    );

    public ToastControlModule() {
        super("ToastControl", "Suppresses recipe, tutorial, advancement, or system popup toasts", Category.MISC);
    }

    public static String classifyToast(Toast toast) {
        if (toast instanceof RecipeToast) {
            return "recipe";
        }
        if (toast instanceof TutorialToast) {
            return "tutorial";
        }
        if (toast instanceof AdvancementToast) {
            return "advancement";
        }
        if (toast instanceof SystemToast) {
            return "system";
        }
        return "other";
    }

    public static boolean shouldBlockCategory(
            String category,
            boolean blockAll,
            boolean blockRecipes,
            boolean blockTutorials,
            boolean blockAdvancements,
            boolean blockSystem
    ) {
        if (blockAll) {
            return true;
        }
        if (category == null) {
            return false;
        }
        return switch (category) {
            case "recipe" -> blockRecipes;
            case "tutorial" -> blockTutorials;
            case "advancement" -> blockAdvancements;
            case "system" -> blockSystem;
            default -> false;
        };
    }

    @EventHandler
    private void onToastAdd(ToastAddEvent event) {
        Toast toast = event.getToast();
        if (toast == null) {
            return;
        }
        String category = classifyToast(toast);
        if (!shouldBlockCategory(
                category,
                blockAll.get(),
                blockRecipes.get(),
                blockTutorials.get(),
                blockAdvancements.get(),
                blockSystem.get()
        )) {
            return;
        }

        if ("advancement".equals(category) && chatRedirect.get() && toast instanceof AdvancementToast advToast) {
            AdvancementEntry entry = ((AdvancementToastAccessor) advToast).neon$getAdvancement();
            if (entry != null && entry.value() != null) {
                entry.value().display().ifPresent(display ->
                        ChatUtils.info("Advancement: " + display.getTitle().getString())
                );
            }
        }
        event.cancel();
    }
}
