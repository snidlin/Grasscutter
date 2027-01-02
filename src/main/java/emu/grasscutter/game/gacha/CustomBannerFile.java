package emu.grasscutter.game.gacha;

import com.google.gson.JsonParser;
import emu.grasscutter.config.ConfigContainer.BannerRotationOptions;
import emu.grasscutter.data.excels.ItemData;
import emu.grasscutter.utils.JsonUtils;
import it.unimi.dsi.fastutil.ints.*;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.function.IntFunction;

/** An explicitly configured banner list. Publish it only when the whole list is valid. */
final class CustomBannerFile {
    private CustomBannerFile() {}

    static Int2ObjectMap<GachaBanner> load(
            Path data, String file, BannerRotationOptions rotation, IntFunction<ItemData> items)
            throws IOException {
        if (!file.matches("[a-zA-Z0-9_.-]+\\.json"))
            throw new IllegalArgumentException("bannerFile must be a JSON filename in the data folder.");
        try (var reader = Files.newBufferedReader(data.resolve(file))) {
            var json = JsonParser.parseReader(reader);
            if (!json.isJsonArray() || json.getAsJsonArray().isEmpty())
                throw new IllegalArgumentException("Expected a non-empty banner list.");

            var loaded = new Int2ObjectOpenHashMap<GachaBanner>();
            var ids = new IntOpenHashSet();
            var errors = new ArrayList<String>();
            int index = 0;
            int autoSortId = 9000;
            for (var entry : json.getAsJsonArray()) {
                index++;
                var problems = new ArrayList<String>();
                String label = "Banner " + index;
                try {
                    if (!entry.isJsonObject()) throw new IllegalArgumentException("Expected an object.");
                    var banner = JsonUtils.decode(entry, GachaBanner.class);
                    label += " (scheduleId " + banner.scheduleId + ")";
                    if (banner.isDisabled()) continue;
                    if (banner.scheduleId <= 0) problems.add("a positive scheduleId is required");
                    else if (!ids.add(banner.scheduleId)) problems.add("duplicate scheduleId");
                    if (banner.sortId < 0) banner.sortId = autoSortId--;
                    var supplied = entry.getAsJsonObject();
                    banner.validateSupplied(items, problems, supplied.has("fallbackItems4Pool1"),
                            supplied.has("fallbackItems4Pool2"));
                    banner.onLoad();
                    if (banner.isDeprecated()) problems.add("contains deprecated fields");
                    banner.ensureFallback4Pools();
                    banner.validateCustom(items, problems);
                    if (problems.isEmpty() && !GachaSystem.skippedInRotation(banner, rotation))
                        loaded.put(banner.scheduleId, banner);
                } catch (RuntimeException e) {
                    problems.add("invalid entry: " + e.getMessage());
                }
                for (String problem : problems) errors.add(label + ": " + problem);
            }
            if (loaded.isEmpty()) errors.add("No enabled banners after applying the rotation settings.");
            if (!errors.isEmpty()) throw new IllegalArgumentException(String.join("\n", errors));
            return loaded;
        }
    }
}
