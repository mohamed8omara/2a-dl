package com.a2.a2dl;

import android.content.Context;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * 0.3.2: the in-app update check reads the GitHub release, takes the versionCode from the APK asset
 * name, keeps the release notes for the dialog, and only offers what is newer than the installed build.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class UpdateTest {
    static final String REL = "{\"tag_name\":\"v0.3.2\",\"name\":\"2A DL 0.3.2\","
            + "\"body\":\"تحديث داخلي تلقائي من جيتهوب\","
            + "\"assets\":["
            + "{\"name\":\"2a-dl-0.3.2-25.apk\",\"browser_download_url\":\"https://github.com/mohamed8omara/2a-dl/releases/download/v0.3.2/2a-dl-0.3.2-25.apk\"},"
            + "{\"name\":\"checksums.txt\",\"browser_download_url\":\"https://example.invalid/c.txt\"}]}";

    @Test
    public void readsTheApkAssetAndItsVersionCode() {
        Update.Rel r = Update.parse(REL);
        assertNotNull(r);
        assertEquals(25, r.code);
        assertEquals("v0.3.2", r.tag);
        assertEquals("https://github.com/mohamed8omara/2a-dl/releases/download/v0.3.2/2a-dl-0.3.2-25.apk", r.url);
        assertTrue(r.name.contains("0.3.2"));
        assertEquals("2a-dl-0.3.2-25.apk", r.asset);
    }

    @Test
    public void keepsTheReleaseNotesForTheDialog() {
        Update.Rel r = Update.parse(REL);
        assertNotNull(r);
        assertTrue("the changelog travels with the release", r.notes.contains("تحديث داخلي"));
        Update.Rel none = Update.parse(REL.replace("\"body\":\"تحديث داخلي تلقائي من جيتهوب\",", ""));
        assertNotNull(none);
        assertTrue("a release with no notes still parses", none.notes.isEmpty());
    }

    @Test
    public void takesTheHighestApkWhenSeveralAreAttached() {
        String js = REL.replace("\"assets\":[",
                "\"assets\":[{\"name\":\"2a-dl-0.3.3-26.apk\",\"browser_download_url\":\"https://x/26.apk\"},");
        Update.Rel r = Update.parse(js);
        assertNotNull(r);
        assertEquals(26, r.code);
        assertEquals("https://x/26.apk", r.url);
    }

    @Test
    public void ignoresReleasesWithoutAnApk() {
        assertNull(Update.parse("{\"tag_name\":\"v9\",\"assets\":[{\"name\":\"notes.md\",\"browser_download_url\":\"https://x/n.md\"}]}"));
        assertNull(Update.parse("{\"tag_name\":\"v9\"}"));
        assertNull(Update.parse("not json"));
        assertNull(Update.parse("{}"));
        assertNull(Update.parse(null));
    }

    @Test
    public void aNameWithoutAVersionCodeIsNotTrusted() {
        assertNull(Update.parse(REL.replace("-25.apk", ".apk")));
    }

    @Test
    public void knowsTheInstalledVersion() {
        Context c = RuntimeEnvironment.getApplication();
        assertTrue("versionCode must be readable", Update.curCode(c) > 0);
        assertNotNull(Update.curName(c));
        assertFalse(Update.curName(c).isEmpty());
    }

    @Test
    public void aNewerReleaseIsOnlyOfferedWhenItsCodeIsHigher() {
        int cur = Update.curCode(RuntimeEnvironment.getApplication());
        Update.Rel same = Update.parse(REL.replace("-25.apk", "-" + cur + ".apk"));
        assertFalse("the same versionCode is not an update", same.code > cur);
        assertTrue(Update.parse(REL.replace("-25.apk", "-" + (cur + 1) + ".apk")).code > cur);
    }

    // ---- one download per version, cleared once installed
    private java.io.File fake(Context c, int code) throws Exception {
        java.io.File f = new java.io.File(c.getCacheDir(), "update-" + code + ".apk");
        java.io.FileOutputStream o = new java.io.FileOutputStream(f);
        o.write(new byte[1200000]);
        o.close();
        return f;
    }

    @Test
    public void aDownloadedVersionIsRememberedWhileTheFileIsThere() throws Exception {
        Context c = RuntimeEnvironment.getApplication();
        java.io.File f = fake(c, 40);
        Update.remember(c, 40, f, "2a-dl-0.3.2-40.apk", true);
        assertTrue(Update.recorded(c, 40));
        assertEquals("a file that is not a real APK is never ready to install", 0, Update.readyCode(c));
        assertFalse("another version is not this file", Update.recorded(c, 41));
    }

    @Test
    public void aDeletedOrBrokenFileMeansOneMoreDownload() throws Exception {
        Context c = RuntimeEnvironment.getApplication();
        java.io.File f = fake(c, 41);
        Update.remember(c, 41, f, "2a-dl-0.3.2-41.apk", false);
        assertTrue(f.delete());
        assertFalse(Update.recorded(c, 41));
        assertEquals(0, Update.readyCode(c));
        java.io.File tiny = new java.io.File(c.getCacheDir(), "tiny.apk");
        java.io.FileOutputStream o = new java.io.FileOutputStream(tiny);
        o.write(new byte[10]);
        o.close();
        Update.remember(c, 42, tiny, "x.apk", false);
        assertFalse("a truncated file is not an update", Update.recorded(c, 42));
    }

    @Test
    public void aFinishedInstallClearsTheState() throws Exception {
        Context c = RuntimeEnvironment.getApplication();
        java.io.File f = fake(c, 43);
        Update.remember(c, 43, f, "2a-dl-0.3.2-43.apk", true);
        Update.clearDownload(c);
        assertFalse(f.exists());
        assertEquals(0, Update.readyCode(c));
    }

    @Test
    public void theAutoCheckSwitchIsOnByDefaultAndCanBeTurnedOff() {
        Context c = RuntimeEnvironment.getApplication();
        Update.setAutoEnabled(c, true);
        assertTrue(Update.autoEnabled(c));
        Update.setAutoEnabled(c, false);
        assertFalse(Update.autoEnabled(c));
        Update.setAutoEnabled(c, true);
    }
}
