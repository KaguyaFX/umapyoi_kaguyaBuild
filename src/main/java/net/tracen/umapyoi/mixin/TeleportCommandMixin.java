package net.tracen.umapyoi.mixin;

import java.util.Set;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.commands.TeleportCommand;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.RelativeMovement;
import net.tracen.umapyoi.race.RaceWorld;

/**
 * /tp and /teleport refuse any destination in the race world (to an entity there, or coordinates with
 * /execute in): players only come and go through the race meeting, which keeps their things. (LookAt is
 * package-private, hence the Object.)
 */
@Mixin(TeleportCommand.class)
public class TeleportCommandMixin {
    @Inject(method = "performTeleport", at = @At("HEAD"))
    private static void umapyoi$notIntoRaceWorld(CommandSourceStack source, Entity entity, ServerLevel level, double x, double y, double z,
            Set<RelativeMovement> relative, float yaw, float pitch, @Coerce Object facing, CallbackInfo ci)
            throws CommandSyntaxException {
        if (RaceWorld.isRaceWorld(level))
            throw new SimpleCommandExceptionType(Component.translatable("umapyoi.race.no_teleport")).create();
    }
}
