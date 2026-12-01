package com.stashhunter.stashhunter;

import com.stashhunter.stashhunter.utils.ChestIndexStore;
import com.stashhunter.stashhunter.utils.ChunkPacketDecoder;
import com.stashhunter.stashhunter.utils.Config;
import com.stashhunter.stashhunter.utils.DiscordWebhook;
import com.stashhunter.stashhunter.utils.TripManager;
import com.stashhunter.stashhunter.commands.StashHunterCommand;
import com.stashhunter.stashhunter.commands.ClearStashesCommand;
import com.stashhunter.stashhunter.commands.ClearPlayersCommand;
import com.stashhunter.stashhunter.commands.ChestIndexCommand;
import com.stashhunter.stashhunter.modules.ChestIndexer;
import com.stashhunter.stashhunter.hud.StashHunterHud;
import com.stashhunter.stashhunter.modules.AltitudeLossDetector;
import com.stashhunter.stashhunter.modules.NewerNewChunks;
import com.stashhunter.stashhunter.modules.StackedMinecartDetector;
import com.stashhunter.stashhunter.modules.StashHunterModule;
import com.stashhunter.stashhunter.modules.StorageLooter;
import com.stashhunter.stashhunter.modules.StuckDetector;
import com.stashhunter.stashhunter.modules.AutoElytraRepair;
import com.stashhunter.stashhunter.modules.SlimeChunkOverlay;
import com.stashhunter.stashhunter.modules.OldChunkNotifier;
import com.stashhunter.stashhunter.modules.ActivatedSpawnerDetector;
import com.stashhunter.stashhunter.modules.CaveDisturbanceDetector;
import com.stashhunter.stashhunter.modules.AutoFirework;
import com.stashhunter.stashhunter.modules.OnlinePlayerActivityDetector;
import com.stashhunter.stashhunter.modules.PlayerAlarms;
import com.stashhunter.stashhunter.modules.AutoLogout;
import com.stashhunter.stashhunter.modules.DroppedItemEsp;
import com.stashhunter.stashhunter.modules.MobGearEsp;
import com.stashhunter.stashhunter.modules.TunnelEsp;
import com.stashhunter.stashhunter.structures.SeedService;
import com.mojang.logging.LogUtils;
import meteordevelopment.meteorclient.addons.GithubRepo;
import meteordevelopment.meteorclient.addons.MeteorAddon;
import meteordevelopment.meteorclient.commands.Commands;
import meteordevelopment.meteorclient.systems.hud.Hud;
import meteordevelopment.meteorclient.systems.hud.HudGroup;
import meteordevelopment.meteorclient.systems.modules.Category;
import meteordevelopment.meteorclient.systems.modules.Modules;
import org.slf4j.Logger;

public class StashHunter extends MeteorAddon {
    public static final Logger LOG = LogUtils.getLogger();
    public static final Category CATEGORY = new Category("Stash-Hunter");
    public static final HudGroup HUD_GROUP = new HudGroup("Stash-Hunter");


    @Override
    public void onInitialize() {
        LOG.info("Initializing Stash-Hunter");

        Config.load();
        Config.validate();
        SeedService.init();

        // No Fabric API lifecycle events available; a JVM hook flushes the debounced config save,
        // a trip save still queued and the queued webhooks. Local files first: they're fast,
        // Discord may block ~3 s.
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            Config.shutdown();
            TripManager.shutdown();
            DiscordWebhook.shutdown();
        }, "StashHunter-Shutdown"));

        ChunkPacketDecoder.init();
        ChestIndexStore.init();

        // Modules
        Modules.get().add(new StashHunterModule());
        Modules.get().add(new StuckDetector());
        Modules.get().add(new AltitudeLossDetector());
        Modules.get().add(new NewerNewChunks());
        Modules.get().add(new AutoElytraRepair());
        Modules.get().add(new SlimeChunkOverlay());
        Modules.get().add(new OldChunkNotifier());
        Modules.get().add(new ActivatedSpawnerDetector());
        Modules.get().add(new AutoFirework());
        Modules.get().add(new OnlinePlayerActivityDetector());
        Modules.get().add(new PlayerAlarms());
        Modules.get().add(new AutoLogout());
        Modules.get().add(new StackedMinecartDetector());
        Modules.get().add(new ChestIndexer());
        Modules.get().add(new StorageLooter());
        Modules.get().add(new CaveDisturbanceDetector());
        Modules.get().add(new DroppedItemEsp());
        Modules.get().add(new MobGearEsp());
        Modules.get().add(new TunnelEsp());

        // Commands
        Commands.add(new StashHunterCommand());
        Commands.add(new ClearStashesCommand());
        Commands.add(new ClearPlayersCommand());
        Commands.add(new ChestIndexCommand());

        // HUD
        Hud.get().register(StashHunterHud.INFO);
    }

    @Override
    public void onRegisterCategories() {
        Modules.registerCategory(CATEGORY);
    }

    @Override
    public String getPackage() {
        return "com.stashhunter.stashhunter";
    }

    @Override
    public GithubRepo getRepo() {
        return new GithubRepo("omtoi101", "Stash-Hunter");
    }
}
