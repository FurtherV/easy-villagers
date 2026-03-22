package de.maxhenkel.easyvillagers.net;

import javax.annotation.Nonnull;

import org.jetbrains.annotations.NotNull;

import de.maxhenkel.corelib.net.Message;
import de.maxhenkel.easyvillagers.events.GuiEvents;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.network.NetworkEvent;


public class MessageCycleTradesUntil implements Message<MessageCycleTradesUntil> {

    private String targetEnchantment;

    public MessageCycleTradesUntil(@Nonnull String targetEnchantment) {
        this.targetEnchantment = targetEnchantment;
    }

    public MessageCycleTradesUntil() {}

    @Override
    public Dist getExecutingSide() {
        return Dist.DEDICATED_SERVER;
    }

    @Override
    public void executeServerSide(NetworkEvent.Context context) {
        GuiEvents.onCycleTradesUntil(context.getSender(), targetEnchantment);
    }

    @Override
    public MessageCycleTradesUntil fromBytes(FriendlyByteBuf packetBuffer) {
        targetEnchantment = packetBuffer.readUtf(128);
        return this;
    }

    @Override
    public void toBytes(FriendlyByteBuf packetBuffer) {
        packetBuffer.writeUtf(targetEnchantment, 128);
    }
}
