package com.stashhunter.stashhunter.seedcracker;

import com.stashhunter.stashhunter.structures.SeedService;
import kaptainwutax.seedcrackerX.api.SeedCrackerAPI;
import net.minecraft.client.Minecraft;

/**
 * Receives the cracked world seed from SeedCracker X through its "seedcrackerx" entrypoint. Only
 * SeedCracker X loads this class, so without the mod its API is never needed at runtime.
 */
public class SeedCrackerEntrypoint implements SeedCrackerAPI {
    @Override
    public void pushWorldSeed(long seed) {
        // SeedCracker X cracks on its own threads; the seed store and the locator live on the client thread.
        Minecraft.getInstance().execute(() -> SeedService.fromSeedCracker(seed));
    }
}
