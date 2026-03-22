package de.maxhenkel.easyvillagers.events;

import de.maxhenkel.easyvillagers.ClientConfig;
import de.maxhenkel.easyvillagers.Main;
import de.maxhenkel.easyvillagers.entity.EasyVillagerEntity;
import de.maxhenkel.easyvillagers.gui.CycleTradesButton;
import de.maxhenkel.easyvillagers.net.MessageCycleTrades;
import de.maxhenkel.easyvillagers.net.MessageCycleTradesUntil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.Map;

public class GuiEvents {

    private static final int AUTO_CYCLE_DELAY_TICKS = 10;
    private static final int MAX_AUTO_CYCLES = 200;

    @OnlyIn(Dist.CLIENT)
    private static boolean autoCycleActive = false;

    @OnlyIn(Dist.CLIENT)
    private static int autoCycleTicks = 0;

    @OnlyIn(Dist.CLIENT)
    private static int autoCycleAttempts = 0;

    @OnlyIn(Dist.CLIENT)
    @SubscribeEvent
    public void onOpenScreen(ScreenEvent.Init.Post event) {
        if (!(event.getScreen() instanceof MerchantScreen merchantScreen)) {
            return;
        }
        if (Minecraft.getInstance().player == null) {
            return;
        }
        if (!Main.SERVER_CONFIG.tradeCycling.get()) {
            return;
        }

        ClientConfig.CycleTradesButtonLocation loc = Main.CLIENT_CONFIG.cycleTradesButtonLocation.get();

        if (loc.equals(ClientConfig.CycleTradesButtonLocation.NONE)) {
            return;
        }

        int posX;

        switch (loc) {
            case TOP_LEFT:
            default:
                posX = merchantScreen.getGuiLeft() + 107;
                break;
            case TOP_RIGHT:
                posX = merchantScreen.getGuiLeft() + 250;
                break;
        }

        event.addListener(new CycleTradesButton(posX, merchantScreen.getGuiTop() + 8, b -> {
            raiseCycleTrades(merchantScreen);
        }, merchantScreen));
    }

    @OnlyIn(Dist.CLIENT)
    @SubscribeEvent
    public void onKeyInput(InputEvent.Key event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        if (event.getKey() != Main.CYCLE_TRADES_KEY.getKey().getValue() || event.getAction() != 0) {
            return;
        }

        if (!Main.SERVER_CONFIG.getConfigSpec().isLoaded() || !Main.SERVER_CONFIG.tradeCycling.get()) {
            return;
        }

        Screen currentScreen = mc.screen;

        if (!(currentScreen instanceof MerchantScreen)) {
            return;
        }

        MerchantScreen screen = (MerchantScreen) currentScreen;

        if (!CycleTradesButton.canCycle(screen.getMenu())) {
            return;
        }

        raiseCycleTrades(screen);
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1F));
    }

    @OnlyIn(Dist.CLIENT)
    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();

        if (!autoCycleActive) {
            return;
        }

        if (mc.player == null || !(mc.screen instanceof MerchantScreen screen)) {
            stopAutoCycle();
            return;
        }

        if (!Main.SERVER_CONFIG.tradeCycling.get()) {
            stopAutoCycle();
            return;
        }

        if (!CycleTradesButton.canCycle(screen.getMenu())) {
            stopAutoCycle();
            return;
        }

        // Stop as soon as the desired enchantment appears in the currently synced trades
        if (CycleTradesButton.hasTargetEnchantedBook(screen.getMenu(), null)) {
            stopAutoCycle();
            return;
        }

        if (autoCycleAttempts >= MAX_AUTO_CYCLES) {
            stopAutoCycle();
            return;
        }

        if (autoCycleTicks > 0) {
            autoCycleTicks--;
            return;
        }

        Main.SIMPLE_CHANNEL.sendToServer(new MessageCycleTrades());
        autoCycleAttempts++;
        autoCycleTicks = AUTO_CYCLE_DELAY_TICKS;
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1F));
    }

    @OnlyIn(Dist.CLIENT)
    private void raiseCycleTrades(MerchantScreen screen) {
        if (!CycleTradesButton.canCycle(screen.getMenu())) {
            return;
        }

        // Already found -> nothing to do
        if (CycleTradesButton.hasTargetEnchantedBook(screen.getMenu(), null)) {
            stopAutoCycle();
            return;
        }

        // If a target enchantment is configured, start the timed auto-cycle loop.
        // Replace hasTargetEnchantmentConfigured() with your actual "target is set" check.
        if (hasTargetEnchantmentConfigured()) {
            //autoCycleActive = true;
            //autoCycleAttempts = 1;
            //autoCycleTicks = AUTO_CYCLE_DELAY_TICKS;

            // first reroll happens immediately, then every 20 ticks afterwards
            String configValue = Main.CLIENT_CONFIG.targetEnchantmentId.get();
            Main.SIMPLE_CHANNEL.sendToServer(new MessageCycleTradesUntil(configValue));
            return;
        }

        // No target configured -> just do a single manual reroll
        stopAutoCycle();
        Main.SIMPLE_CHANNEL.sendToServer(new MessageCycleTrades());
    }

    @OnlyIn(Dist.CLIENT)
    private void stopAutoCycle() {
        autoCycleActive = false;
        autoCycleTicks = 0;
        autoCycleAttempts = 0;
    }

    @OnlyIn(Dist.CLIENT)
    private boolean hasTargetEnchantmentConfigured() {
        return !Main.CLIENT_CONFIG.targetEnchantmentId.get().isBlank();
    }

    public static void onCycleTradesUntil(ServerPlayer player, String targetEnchantment) {
        if (!Main.SERVER_CONFIG.tradeCycling.get()) {
            return;
        }

        if (!(player.containerMenu instanceof MerchantMenu)) {
            return;
        }
        MerchantMenu container = (MerchantMenu) player.containerMenu;

        if (container.getTraderXp() > 0 && container.tradeContainer.getActiveOffer() != null) {
            return;
        }

        if (!(container.trader instanceof Villager)) {
            return;
        }

        Villager villager = (Villager) container.trader;
        boolean done = CycleTradesButton.hasTargetEnchantedBook(container, targetEnchantment);
        int remainingCycles = 200;

        while(!done && remainingCycles > 0) {            
            villager.offers = null;
            EasyVillagerEntity.recalculateOffers(villager);

            done = CycleTradesButton.hasTargetEnchantedBook(container, targetEnchantment);
            remainingCycles--;
        }

        player.sendMerchantOffers(container.containerId, villager.getOffers(), villager.getVillagerData().getLevel(), villager.getVillagerXp(), villager.showProgressBar(), villager.canRestock());
    }

    public static void onCycleTrades(ServerPlayer player) {
        if (!Main.SERVER_CONFIG.tradeCycling.get()) {
            return;
        }

        if (!(player.containerMenu instanceof MerchantMenu)) {
            return;
        }
        MerchantMenu container = (MerchantMenu) player.containerMenu;

        if (container.getTraderXp() > 0 && container.tradeContainer.getActiveOffer() != null) {
            return;
        }

        if (!(container.trader instanceof Villager)) {
            return;
        }

        Villager villager = (Villager) container.trader;
        villager.offers = null;
        EasyVillagerEntity.recalculateOffers(villager);
        player.sendMerchantOffers(container.containerId, villager.getOffers(), villager.getVillagerData().getLevel(), villager.getVillagerXp(), villager.showProgressBar(), villager.canRestock());
    }

}
