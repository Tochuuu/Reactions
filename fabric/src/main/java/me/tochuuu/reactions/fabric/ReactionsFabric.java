package me.tochuuu.reactions.fabric;

import me.tochuuu.reactions.Reactions;
import net.fabricmc.api.ModInitializer;

public final class ReactionsFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        Reactions.init();
        ReactionsFabricNetworking.init();
    }
}
