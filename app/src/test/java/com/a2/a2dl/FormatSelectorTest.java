package com.a2.a2dl;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

public class FormatSelectorTest {

    @Test
    public void everyStandardHeightIsOffered() {
        List<String> heights = Arrays.asList(FormatSelector.VIDEO_HEIGHTS);
        for (String height : new String[]{"144", "240", "360", "480", "720", "1080"}) {
            assertTrue("missing " + height + "p", heights.contains(height));
        }
        assertTrue(heights.contains("best"));
    }

    @Test
    public void lowHeightUsesAnAtMostFilter() {
        assertEquals("[height<=144]", FormatSelector.videoHeightFilter("144"));
        assertEquals("[height<=360]", FormatSelector.videoHeightFilter("360"));
        assertEquals("", FormatSelector.videoHeightFilter("best"));
    }

    @Test
    public void videoFormatKeepsAudioAndFallbacks() {
        String format = FormatSelector.videoFormat("240", "auto", "auto");
        assertTrue(format.contains("bv*[height<=240]+ba"));
        assertTrue("must still fall back to a single file", format.endsWith("/b"));
    }

    @Test
    public void audioFormatUntouched() {
        assertEquals("ba[ext=m4a]/ba/b", FormatSelector.audioFormat("m4a"));
    }

    @Test
    public void keepMeansNoExtensionFilter() {
        assertEquals("ba/b", FormatSelector.audioFormat(FormatSelector.AUDIO_KEEP));
    }

    @Test
    public void losslessSourceKeepsItsCodec() {
        assertEquals("flac", FormatSelector.resolveAudioFormat(FormatSelector.AUDIO_KEEP, "flac"));
        assertEquals("wav", FormatSelector.resolveAudioFormat(FormatSelector.AUDIO_KEEP, "pcm_s16le"));
    }

    @Test
    public void lossySourceStillGoesToM4a() {
        assertEquals("m4a", FormatSelector.resolveAudioFormat(FormatSelector.AUDIO_KEEP, "aac"));
        assertEquals("m4a", FormatSelector.resolveAudioFormat(FormatSelector.AUDIO_KEEP, "opus"));
        assertEquals("m4a", FormatSelector.resolveAudioFormat(FormatSelector.AUDIO_KEEP, ""));
    }

    @Test
    public void explicitChoiceWins() {
        assertEquals("mp3", FormatSelector.resolveAudioFormat("mp3", "flac"));
        assertEquals("flac", FormatSelector.resolveAudioFormat("flac", "aac"));
    }

    @Test
    public void flacNeverGetsAnAudioQualityFlag() {
        List<String> args = FormatSelector.extraArgs(FormatSelector.KIND_AUDIO, "flac", "320");
        assertTrue(args.contains("--extract-audio"));
        assertTrue(args.contains("--audio-format"));
        assertEquals("flac", args.get(args.indexOf("--audio-format") + 1));
        assertFalse("lossless target must not take --audio-quality", args.contains("--audio-quality"));
    }

    @Test
    public void mp3KeepsItsQualityFlag() {
        List<String> args = FormatSelector.extraArgs(FormatSelector.KIND_AUDIO, "mp3", "320");
        assertTrue(args.contains("--audio-quality"));
        assertEquals("320K", args.get(args.indexOf("--audio-quality") + 1));
    }

    @Test
    public void keepLabelIsArabic() {
        assertEquals("زي الأصلي", FormatSelector.label(FormatSelector.KIND_AUDIO, "keep", "best", "auto"));
    }

    @Test
    public void audioDefaultsToMp3() {
        assertEquals("mp3", FormatSelector.AUDIO_FORMATS[0]);
        assertEquals("mp3", FormatSelector.resolveAudioFormat("", null));
        assertEquals("mp3", FormatSelector.resolveAudioFormat(null, "aac"));
        assertEquals("mp3", FormatSelector.label(FormatSelector.KIND_AUDIO, "", "best", "auto"));
    }

    @Test
    public void mp3IsATargetNotASourceFilter() {
        assertEquals("ba/b", FormatSelector.audioFormat(FormatSelector.AUDIO_DEFAULT));
        assertEquals("ba/b", FormatSelector.audioFormat("flac"));
    }

    @Test
    public void defaultAudioRunsExtractAudioToMp3() {
        List<String> args = FormatSelector.extraArgs(FormatSelector.KIND_AUDIO, "", "best");
        assertTrue(args.contains("--extract-audio"));
        assertEquals("mp3", args.get(args.indexOf("--audio-format") + 1));
        assertFalse("best quality takes no flag", args.contains("--audio-quality"));
    }

    @Test
    public void rawAudioSkipsExtractionEntirely() {
        assertTrue(FormatSelector.extraArgs(FormatSelector.KIND_AUDIO,
                FormatSelector.AUDIO_RAW, "best").isEmpty());
        assertEquals("ba/b", FormatSelector.audioFormat(FormatSelector.AUDIO_RAW));
        assertEquals("زي الأصلي", FormatSelector.label(FormatSelector.KIND_AUDIO,
                FormatSelector.AUDIO_RAW, "best", "auto"));
    }
}
