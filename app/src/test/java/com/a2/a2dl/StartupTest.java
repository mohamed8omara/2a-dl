package com.a2.a2dl;

import static org.junit.Assert.assertNotNull;

import android.content.Intent;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = {24, 33, 35})
public class StartupTest {

    @Test
    public void mainActivityStarts() {
        ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class).setup();
        assertNotNull(controller.get());
    }

    @Test
    public void shareSheetStarts() {
        Intent intent = new Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, "https://www.youtube.com/watch?v=dQw4w9WgXcQ");
        ActivityController<FormatSheetActivity> controller =
                Robolectric.buildActivity(FormatSheetActivity.class, intent).setup();
        assertNotNull(controller.get());
    }
}
