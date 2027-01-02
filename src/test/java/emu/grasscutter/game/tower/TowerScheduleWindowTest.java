package emu.grasscutter.game.tower;

import static emu.grasscutter.config.Configuration.GAME_OPTIONS;
import static org.junit.jupiter.api.Assertions.*;

import emu.grasscutter.ServerResourceFixture;
import emu.grasscutter.config.ConfigContainer.GameOptions.TowerOptions;
import emu.grasscutter.utils.ServerClock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Date;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.parallel.ResourceLock;

@ExtendWith(ServerResourceFixture.class)
@ResourceLock("GameData")
class TowerScheduleWindowTest {
    private TowerOptions originalOptions;
    private String originalTimeZone;
    private TowerSystem tower;
    private TowerScheduleConfig config;

    @BeforeEach
    void configureTower() {
        originalOptions = GAME_OPTIONS.tower;
        originalTimeZone = GAME_OPTIONS.serverTimeZone;
        GAME_OPTIONS.tower = new TowerOptions();
        tower = new TowerSystem(null);
        config = tower.getTowerScheduleConfig();
        assertNotNull(config);
        config.setScheduleStartTime(null);
        config.setNextScheduleChangeTime(null);
    }

    @AfterEach
    void restoreTowerOptions() {
        GAME_OPTIONS.tower = originalOptions;
        GAME_OPTIONS.serverTimeZone = originalTimeZone;
    }

    @Test
    void preservesAnActiveConfiguredWindow() {
        Date start = date(2026, 10, 1, 0, 0);
        Date end = date(2026, 11, 1, 0, 0);
        configureWindow(start, end);

        var window = tower.getScheduleWindow(date(2026, 10, 7, 12, 0));

        assertEquals(start, window.startTime());
        assertEquals(end, window.endTime());
    }

    @Test
    void preservesAConfiguredWindowThatStartsInTheFuture() {
        Date start = date(2026, 10, 15, 0, 0);
        Date end = date(2026, 11, 1, 0, 0);
        configureWindow(start, end);

        var window = tower.getScheduleWindow(date(2026, 10, 7, 12, 0));

        assertEquals(start, window.startTime());
        assertEquals(end, window.endTime());
    }

    @Test
    void missingEitherOrBothEndpointsUsesTheCurrentMonthlyWindow() {
        Date now = date(2026, 10, 7, 12, 0);
        Date start = date(2026, 10, 1, 0, 0);
        Date end = date(2026, 11, 1, 0, 0);

        configureWindow(null, end);
        assertWindow(now, date(2026, 9, 16, 4, 0), date(2026, 10, 16, 4, 0));
        configureWindow(start, null);
        assertWindow(now, date(2026, 9, 16, 4, 0), date(2026, 10, 16, 4, 0));
        configureWindow(null, null);
        assertWindow(now, date(2026, 9, 16, 4, 0), date(2026, 10, 16, 4, 0));
    }

    @Test
    void anExpiredWindowUsesTheCurrentMonthlyWindow() {
        configureWindow(date(2022, 6, 1, 0, 0), date(2022, 6, 30, 0, 0));

        assertWindow(date(2026, 10, 7, 12, 0), date(2026, 9, 16, 4, 0), date(2026, 10, 16, 4, 0));
    }

    @Test
    void aWindowEndingAtNowUsesTheCurrentMonthlyWindow() {
        Date now = date(2026, 10, 7, 12, 0);
        configureWindow(date(2026, 10, 1, 0, 0), now);

        assertWindow(now, date(2026, 9, 16, 4, 0), date(2026, 10, 16, 4, 0));
    }

    @Test
    void equalEndpointsUseTheCurrentMonthlyWindow() {
        Date endpoint = date(2026, 10, 15, 0, 0);
        configureWindow(endpoint, endpoint);

        assertWindow(date(2026, 10, 7, 12, 0), date(2026, 9, 16, 4, 0), date(2026, 10, 16, 4, 0));
    }

    @Test
    void reversedEndpointsUseTheCurrentMonthlyWindow() {
        configureWindow(date(2026, 11, 1, 0, 0), date(2026, 10, 15, 0, 0));

        assertWindow(date(2026, 10, 7, 12, 0), date(2026, 9, 16, 4, 0), date(2026, 10, 16, 4, 0));
    }

    @Test
    void theMinuteBeforeRolloverBelongsToThePreviousDay() {
        GAME_OPTIONS.tower.rotate = true;
        assertWindow(date(2026, 10, 7, 3, 59), date(2026, 10, 6, 4, 0), date(2026, 10, 7, 4, 0));
    }

    @Test
    void rolloverStartsTheNewDailyWindow() {
        GAME_OPTIONS.tower.rotate = true;
        assertWindow(date(2026, 10, 7, 4, 0), date(2026, 10, 7, 4, 0), date(2026, 10, 8, 4, 0));
    }

    @Test
    void aDailyWindowCanCrossTheYearBoundary() {
        GAME_OPTIONS.tower.rotate = true;
        assertWindow(date(2027, 1, 1, 3, 59), date(2026, 12, 31, 4, 0), date(2027, 1, 1, 4, 0));
        assertWindow(date(2027, 1, 1, 4, 0), date(2027, 1, 1, 4, 0), date(2027, 1, 2, 4, 0));
    }

    @Test
    void rotationUsesTheDailyWindowInsteadOfTheStaticConfig() {
        GAME_OPTIONS.tower.rotate = true;
        configureWindow(date(2022, 6, 1, 0, 0), date(2030, 6, 30, 0, 0));

        assertWindow(date(2026, 10, 7, 12, 0), date(2026, 10, 7, 4, 0), date(2026, 10, 8, 4, 0));
    }

    @Test
    void aPinnedScheduleResetsMonthlyEvenWhenRotationIsEnabled() {
        GAME_OPTIONS.tower.scheduleId = 45;
        GAME_OPTIONS.tower.rotate = true;
        configureWindow(date(2022, 6, 1, 0, 0), date(2030, 6, 30, 0, 0));

        assertWindow(date(2026, 10, 7, 12, 0), date(2026, 9, 16, 4, 0), date(2026, 10, 16, 4, 0));
        assertEquals(45, GAME_OPTIONS.tower.scheduleId);
    }

    @Test
    void theShippedWindowOfYearsResetsMonthlyOnTheSixteenth() {
        configureWindow(date(2022, 6, 1, 0, 0), date(2030, 6, 30, 0, 0));

        assertWindow(date(2026, 12, 13, 10, 0), date(2026, 11, 16, 4, 0), date(2026, 12, 16, 4, 0));
        assertWindow(date(2026, 12, 16, 3, 59), date(2026, 11, 16, 4, 0), date(2026, 12, 16, 4, 0));
        assertWindow(date(2026, 12, 16, 4, 0), date(2026, 12, 16, 4, 0), date(2027, 1, 16, 4, 0));
        assertWindow(date(2027, 1, 2, 0, 0), date(2026, 12, 16, 4, 0), date(2027, 1, 16, 4, 0));
    }

    @Test
    void aWeeklyResetOverridesAConfiguredWindowAtTheChosenDayAndHour() {
        GAME_OPTIONS.tower.weeklyResetDay = 1;
        GAME_OPTIONS.tower.weeklyResetHour = 6;
        configureWindow(date(2026, 12, 15, 0, 0), date(2027, 1, 15, 0, 0));
        assertWindow(date(2027, 1, 4, 5, 59), date(2026, 12, 28, 6, 0), date(2027, 1, 4, 6, 0));
        assertWindow(date(2027, 1, 4, 6, 0), date(2027, 1, 4, 6, 0), date(2027, 1, 11, 6, 0));
    }

    @Test
    void weeklyResetWorksForPinnedSchedulesButDoesNotChangeDailyRotation() {
        GAME_OPTIONS.tower.weeklyResetDay = 1;
        GAME_OPTIONS.tower.rotate = true;
        assertWindow(date(2027, 1, 4, 10, 0), date(2027, 1, 4, 4, 0), date(2027, 1, 5, 4, 0));
        GAME_OPTIONS.tower.scheduleId = 45;
        assertWindow(date(2027, 1, 4, 10, 0), date(2027, 1, 4, 4, 0), date(2027, 1, 11, 4, 0));
        assertEquals(45, GAME_OPTIONS.tower.scheduleId);
    }

    @Test
    void invalidWeeklyDayKeepsTheNativeWindowAndInvalidHourUsesFour() {
        GAME_OPTIONS.tower.weeklyResetDay = -1;
        assertWindow(date(2027, 1, 4, 10, 0), date(2026, 12, 16, 4, 0), date(2027, 1, 16, 4, 0));
        GAME_OPTIONS.tower.weeklyResetDay = 8;
        assertWindow(date(2027, 1, 4, 10, 0), date(2026, 12, 16, 4, 0), date(2027, 1, 16, 4, 0));
        GAME_OPTIONS.tower.weeklyResetDay = 1;
        GAME_OPTIONS.tower.weeklyResetHour = 24;
        assertWindow(date(2027, 1, 4, 10, 0), date(2027, 1, 4, 4, 0), date(2027, 1, 11, 4, 0));
        GAME_OPTIONS.tower.weeklyResetHour = -1;
        assertWindow(date(2027, 1, 4, 10, 0), date(2027, 1, 4, 4, 0), date(2027, 1, 11, 4, 0));
        GAME_OPTIONS.tower.weeklyResetHour = 0;
        assertWindow(date(2027, 1, 4, 0, 0), date(2027, 1, 4, 0, 0), date(2027, 1, 11, 0, 0));
    }

    @Test
    void aWeeklyResetSpanningTheSpringClockChangeKeepsItsLocalHour() {
        GAME_OPTIONS.serverTimeZone = "America/Denver";
        GAME_OPTIONS.tower.weeklyResetDay = 7;
        GAME_OPTIONS.tower.weeklyResetHour = 2;
        // March 14 has no local 02:00; it advances to 03:00 on that date only.
        assertWindow(date(2027, 3, 14, 1, 59), date(2027, 3, 7, 2, 0), date(2027, 3, 14, 3, 0));
        assertWindow(date(2027, 3, 14, 3, 0), date(2027, 3, 14, 3, 0), date(2027, 3, 21, 2, 0));
    }

    @Test
    void aRepeatedLocalHourResetsOnlyOnceAtTheEarlierOffset() {
        GAME_OPTIONS.serverTimeZone = "America/Denver";
        GAME_OPTIONS.tower.weeklyResetDay = 7;
        GAME_OPTIONS.tower.weeklyResetHour = 1;
        var start = Date.from(Instant.parse("2027-11-07T07:00:00Z"));
        assertWindow(
                Date.from(Instant.parse("2027-11-07T06:59:59Z")),
                date(2027, 10, 31, 1, 0),
                start);
        assertWindow(start, start, date(2027, 11, 14, 1, 0));
        assertWindow(
                Date.from(Instant.parse("2027-11-07T08:30:00Z")),
                start,
                date(2027, 11, 14, 1, 0));
    }

    private void configureWindow(Date start, Date end) {
        config.setScheduleStartTime(start);
        config.setNextScheduleChangeTime(end);
    }

    private void assertWindow(Date now, Date start, Date end) {
        var window = tower.getScheduleWindow(now);
        assertEquals(start, window.startTime());
        assertEquals(end, window.endTime());
        assertFalse(window.startTime().after(now));
        assertTrue(window.endTime().after(now));
    }

    private static Date date(int year, int month, int day, int hour, int minute) {
        return Date.from(
                LocalDateTime.of(year, month, day, hour, minute)
                        .atZone(ServerClock.zone())
                        .toInstant());
    }
}
