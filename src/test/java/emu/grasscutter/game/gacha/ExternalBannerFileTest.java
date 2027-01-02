package emu.grasscutter.game.gacha;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.Gson;
import emu.grasscutter.config.ConfigContainer.BannerRotationOptions;
import emu.grasscutter.config.ConfigContainer.GameOptions;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ExternalBannerFileTest {
    @TempDir Path data;

    private static final String FILE = "Banners.custom.json";
    private static final String BANNER =
            """
            {"scheduleId":1234,"prefabPath":"test","bannerType":"STANDARD"}
            """;

    private void write(String json) throws IOException {
        Files.writeString(data.resolve(FILE), json);
    }

    @Test
    void existingConfigurationsKeepTheBundledList() {
        assertFalse(GachaSystem.hasCustomBannerFile(new GameOptions().bannerFile));
        assertFalse(
                GachaSystem.hasCustomBannerFile(new Gson().fromJson("{}", GameOptions.class).bannerFile));
        assertFalse(GachaSystem.hasCustomBannerFile(null));
        assertFalse(GachaSystem.hasCustomBannerFile(" "));
        assertTrue(GachaSystem.hasCustomBannerFile(FILE));
    }

    @Test
    void onlyBundledListsCanBeReloaded() {
        assertTrue(GachaSystem.canReloadBanners("", null));
        assertFalse(GachaSystem.canReloadBanners("", FILE));
        assertFalse(GachaSystem.canReloadBanners(FILE, ""));
        assertFalse(GachaSystem.canReloadBanners(FILE, FILE));
    }

    @Test
    void theCustomListUsesNativeDefaultsAndDoesNotAddBundledBanners() throws Exception {
        write("[" + BANNER + "]");
        var rotation = new BannerRotationOptions();
        rotation.enabled = true;
        var banners = GachaSystem.loadCustomBanners(data, FILE, rotation);
        assertEquals(1, banners.size());
        var banner = banners.get(1234);
        assertNotNull(banner);
        assertEquals("UI_Tab_test", banner.getPreviewPrefabPath());
    }

    @Test
    void rotationFiltersTheCustomListWithoutAddingBundledBanners() throws Exception {
        write("[" + BANNER + """
                ,{"scheduleId":1235,"prefabPath":"test2","bannerType":"WEAPON","beginTime":100}
                ]
                """);
        var rotation = new BannerRotationOptions();
        rotation.enabled = true;
        assertEquals(1, GachaSystem.loadCustomBanners(data, FILE, rotation).size());
        rotation.weaponBanners = true;
        assertEquals(2, GachaSystem.loadCustomBanners(data, FILE, rotation).size());
    }

    @Test
    void aMissingOrMalformedFileDoesNotFallBack() throws IOException {
        assertThrows(IOException.class, () -> GachaSystem.loadCustomBanners(data, FILE, null));
        for (String json : new String[] {"[", "null", "[]", "[null]", "[{}]"}) {
            write(json);
            assertThrows(
                    RuntimeException.class,
                    () -> GachaSystem.loadCustomBanners(data, FILE, null));
        }
    }

    @Test
    void duplicateScheduleIdsAndDeprecatedEntriesAreRejected() throws IOException {
        write("[" + BANNER + "," + BANNER + "]");
        assertThrows(
                IllegalArgumentException.class,
                () -> GachaSystem.loadCustomBanners(data, FILE, null));
        write(
                """
                [{"scheduleId":1234,"prefabPath":"test","softPity":1}]
                """);
        assertThrows(
                IllegalArgumentException.class,
                () -> GachaSystem.loadCustomBanners(data, FILE, null));
    }

    @Test
    void disabledEntriesAreSkippedButAnEntirelyDisabledListIsRejected() throws IOException {
        write(
                """
                [{"scheduleId":1234,"prefabPath":"test","disabled":true}]
                """);
        assertThrows(
                IllegalArgumentException.class,
                () -> GachaSystem.loadCustomBanners(data, FILE, null));
    }

    @Test
    void filenamesMustStayInTheDataFolder() {
        for (String file :
                new String[] {"../other.json", "/other.json", "C:/other.json", "other.tsv"}) {
            assertThrows(
                    IllegalArgumentException.class,
                    () -> GachaSystem.loadCustomBanners(data, file, null));
        }
    }
}
