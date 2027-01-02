package app.shizutalk.transcription;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.Test;

public class MissedSpeechTest {
    private static float[] speech(int frames, int[]... spans) {
        float[] e = new float[frames];
        Arrays.fill(e, 1e-7f);
        for (int[] s : spans) Arrays.fill(e, s[0], s[1], 1e-2f);
        return e;
    }

    private static TimedWords.Word word(String text, double start, double end) {
        return new TimedWords.Word(text, start, end, false);
    }

    private static List<TimedWords.Word> heard(String... words) {
        List<TimedWords.Word> out = new ArrayList<>();
        for (int i = 0; i < words.length; i++) out.add(word(words[i], 0.4 + i * 0.5, 0.7 + i * 0.5));
        return out;
    }

    @Test
    public void findsSpeechThatGotNoWords() {
        float[] e = speech(1000, new int[]{100, 300}, new int[]{500, 540});
        List<MissedSpeech.Span> out = MissedSpeech.find(e, 1000, null, Collections.singletonList(word("long", 1, 3)));
        assertEquals(1, out.size());
        assertTrue(out.get(0).from <= 500 && out.get(0).to >= 540);
    }

    @Test
    public void aShortWordWithATinyTimeCountsAsHeard() {
        float[] e = speech(1000, new int[]{500, 550});
        assertTrue(MissedSpeech.find(e, 1000, null, Collections.singletonList(word("yes", 5.3, 5.34))).isEmpty());
    }

    @Test
    public void theOtherSidesVoiceAndClicksAreLeftAlone() {
        float[] e = speech(1000, new int[]{200, 260}, new int[]{500, 508});
        boolean[] leaked = new boolean[1000];
        Arrays.fill(leaked, 190, 270, true);
        assertTrue(MissedSpeech.find(e, 1000, leaked, Collections.emptyList()).isEmpty());
    }

    @Test
    public void silenceHasNothingToFind() {
        assertTrue(MissedSpeech.find(new float[1000], 1000, null, Collections.emptyList()).isEmpty());
        assertTrue(MissedSpeech.find(new float[0], 0, null, Collections.emptyList()).isEmpty());
    }

    @Test
    public void wordsCountOnlyWhenBothTimesAgree() {
        assertEquals(1, MissedSpeech.agreed(heard("Yes,", "yes."), 8000, 5).size());
        assertEquals(2, MissedSpeech.agreed(heard("No", "problem,", "no", "problem."), 8000, 5).size());
        assertTrue(MissedSpeech.agreed(heard("Yes,", "guess."), 8000, 5).isEmpty());
        assertTrue(MissedSpeech.agreed(heard("Yes"), 8000, 5).isEmpty());
        assertTrue(MissedSpeech.agreed(heard(".", "."), 8000, 5).isEmpty());
        assertTrue(MissedSpeech.agreed(heard(), 8000, 5).isEmpty());
    }

    @Test
    public void foundWordsStayInsideTheirPlaceInTheCall() {
        for (TimedWords.Word w : MissedSpeech.agreed(heard("no", "problem", "no", "problem"), 8000, 5)) {
            assertTrue(w.start >= 5 && w.end <= 5.5 && w.start <= w.end);
        }
    }

    @Test
    public void aWordHeardTwiceIsWrittenOnce() {
        List<TimedWords.Word> all = MissedSpeech.join(Collections.singletonList(word("Okay,", 4.0, 4.04)),
                Arrays.asList(word("okay", 4.1, 4.4), word("so", 4.6, 4.8)));
        assertEquals(2, all.size());
        assertEquals("so", all.get(1).text);
    }

    @Test
    public void textWithoutSpacesCanBeCutDifferentlyTheSecondTime() {
        assertEquals(1, MissedSpeech.agreed(heard("はい", "は", "い"), 8000, 5).size());
        assertTrue(MissedSpeech.agreed(heard("はいは", "い"), 8000, 5).isEmpty());
    }

    @Test
    public void aNoisyLongCallIsLimited() {
        float[] e = new float[720_000];
        for (int f = 0; f < e.length; f++) e[f] = f % 700 < 590 ? 1e-2f : 1e-7f;
        int total = 0;
        for (MissedSpeech.Span s : MissedSpeech.find(e, e.length, null, Collections.emptyList())) total += s.to - s.from;
        assertTrue(total > 0 && total < MissedSpeech.MOST_FRAMES + 700);
    }

    @Test
    public void bothCopiesFollowEachOtherTooCloselyToEndASentence() {
        float[] clip = new float[3200];
        Arrays.fill(clip, 0.5f);
        float[] sound = MissedSpeech.twice(clip);
        int quarter = MissedSpeech.RATE / 4;
        int first = -1, last = -1, longestGap = 0;
        for (int i = 0; i < sound.length; i++) {
            if (sound[i] != 0) {
                if (first < 0) first = i;
                if (last >= 0) longestGap = Math.max(longestGap, i - last - 1);
                last = i;
            }
        }
        assertEquals(2 * clip.length, countNonZero(sound));
        assertTrue(longestGap > 0 && longestGap < quarter);
        assertTrue(sound.length - last - 1 < quarter);
        assertTrue(first > 0);
    }

    @Test
    public void theCallBeforeTheClipComesFirstAndItsWordsAreLeftOut() {
        float[] before = new float[MissedSpeech.CONTEXT];
        Arrays.fill(before, 0.25f);
        float[] clip = new float[3200];
        Arrays.fill(clip, 0.5f);
        float[] sound = MissedSpeech.twice(before, clip);
        assertEquals(0.25f, sound[0], 0);
        assertEquals(0.5f, sound[before.length], 0);
        double lead = (double) before.length / MissedSpeech.RATE;
        List<TimedWords.Word> heard = Arrays.asList(word("tomorrow", lead - 0.6, lead - 0.3), word("fine,", lead + 0.05, lead + 0.1),
                word("fine.", lead + 0.4, lead + 0.45));
        List<TimedWords.Word> out = MissedSpeech.agreed(heard, clip.length, 7, before.length);
        assertEquals(1, out.size());
        assertEquals("fine,", out.get(0).text);
        assertTrue(out.get(0).start >= 7 && out.get(0).start < 7.2);
        assertTrue(MissedSpeech.agreed(Arrays.asList(word("tomorrow", lead - 0.6, lead - 0.3), word("fine.", lead + 0.4, lead + 0.45)),
                clip.length, 7, before.length).isEmpty());
    }

    @Test
    public void aLatinLineStandingAloneInAnotherScriptIsHeardAgain() {
        List<TimedWords.Word> words = Arrays.asList(word("שלום", 1, 1.3), word("לכולם", 1.4, 1.8), word("He", 4, 4.1), word("just", 4.2, 4.4),
                word("אני", 7, 7.2), word("בדדליין", 7.3, 7.6), word("deadline", 7.7, 7.9), word("עכשיו", 8, 8.3), word("12", 12, 12.2));
        List<TimedWords.Word> out = MissedSpeech.trusted(words);
        assertEquals(7, out.size());
        for (TimedWords.Word w : out) assertTrue(!w.text.equals("He") && !w.text.equals("just"));
        assertEquals("deadline", out.get(4).text);
        assertEquals("12", out.get(6).text);
    }

    @Test
    public void latinIsDoubtedOnlyWhenTheLanguageAndTheCallAreInAnotherScript() {
        List<TimedWords.Word> hebrew = Arrays.asList(word("שלום", 1, 1.3), word("לכולם", 1.4, 1.8), word("He", 4, 4.1));
        List<TimedWords.Word> english = new ArrayList<>();
        String[] said = "I wanted to ask you something about the meeting tomorrow morning".split(" ");
        for (int i = 0; i < said.length; i++) english.add(word(said[i], i, i + 0.5));
        assertTrue(MissedSpeech.doubtsLatin(false, false, hebrew));
        assertTrue(MissedSpeech.doubtsLatin(false, false, Collections.singletonList(word("He", 4, 4.1))));
        assertTrue(MissedSpeech.doubtsLatin(false, false, Collections.emptyList()));
        assertTrue(!MissedSpeech.doubtsLatin(false, false, english));
        assertTrue(!MissedSpeech.doubtsLatin(true, false, hebrew));
    }

    @Test
    public void onlyWordsInTheCallsOwnScriptOrNumbersAreAdded() {
        List<TimedWords.Word> out = MissedSpeech.notLatin(Arrays.asList(word("Yes,", 1, 1.2), word("כן", 2, 2.2), word("7", 3, 3.1)));
        assertEquals(2, out.size());
        assertEquals("כן", out.get(0).text);
    }

    @Test
    public void theOtherSideTalkingDuringASpanIsSeen() {
        boolean[] voice = MissedSpeech.voice(speech(1000, new int[]{100, 300}), 1000, null);
        assertTrue(MissedSpeech.talking(voice, new MissedSpeech.Span(150, 250)));
        assertTrue(MissedSpeech.talking(voice, new MissedSpeech.Span(260, 360)));
        assertTrue(!MissedSpeech.talking(voice, new MissedSpeech.Span(295, 395)));
        assertTrue(!MissedSpeech.talking(voice, new MissedSpeech.Span(320, 400)));
        assertTrue(!MissedSpeech.talking(null, new MissedSpeech.Span(150, 250)));
    }

    @Test
    public void ourOwnWordsLeakingIntoTheOtherSideAreNotTheirVoice() {
        float[] other = speech(1000, new int[]{100, 300}, new int[]{500, 560});
        boolean[] leaked = new boolean[1000];
        Arrays.fill(leaked, 495, 565, true);
        boolean[] voice = MissedSpeech.voice(other, 1000, leaked);
        assertTrue(MissedSpeech.talking(voice, new MissedSpeech.Span(150, 250)));
        assertTrue(!MissedSpeech.talking(voice, new MissedSpeech.Span(500, 560)));
    }

    @Test
    public void aFewLatinWordsOverAndOverAreDoubted() {
        List<TimedWords.Word> hum = new ArrayList<>();
        String[] said = {"He", "just", "went", "back"};
        for (int i = 0; i < 60; i++) hum.add(word(said[i % said.length], i, i + 0.5));
        assertTrue(MissedSpeech.doubtsLatin(false, false, hum));
    }

    @Test
    public void latinRepliesAreDoubtedUnlessTheOtherSideSpeaksLatin() {
        List<TimedWords.Word> replies = new ArrayList<>();
        String[] said = {"Hello,", "Okay,", "yeah.", "Maybe,", "Something.", "Really,", "never.", "Morning,", "Tomorrow."};
        for (int i = 0; i < said.length; i++) replies.add(word(said[i], i * 5, i * 5 + 0.5));
        assertTrue(MissedSpeech.doubtsLatin(false, false, replies));
        assertTrue(!MissedSpeech.doubtsLatin(false, true, replies));
        assertTrue(MissedSpeech.doubtsLatin(false, true, Arrays.asList(word("שלום", 1, 1.3), word("לכולם", 1.4, 1.8), word("He", 4, 4.1))));
    }

    @Test
    public void oneCopyIsFollowedByAShortOrALongSilence() {
        float[] clip = new float[3200];
        Arrays.fill(clip, 0.5f);
        float[] brief = MissedSpeech.once(clip, false);
        float[] longer = MissedSpeech.once(clip, true);
        assertEquals(clip.length, countNonZero(brief));
        assertEquals(clip.length, countNonZero(longer));
        assertTrue(longer.length - brief.length > MissedSpeech.RATE / 2);
        assertEquals(0, brief[0], 0);
    }

    @Test
    public void wordsHeardInOneCopyKeepTheirPlaceInTheCall() {
        double lead = (double) MissedSpeech.CONTEXT / MissedSpeech.RATE;
        List<TimedWords.Word> heard = Arrays.asList(word("tomorrow", lead - 0.6, lead - 0.3), word("no", lead + 0.1, lead + 0.9));
        List<TimedWords.Word> out = MissedSpeech.placed(heard, MissedSpeech.RATE / 2, 7, MissedSpeech.CONTEXT);
        assertEquals(1, out.size());
        assertEquals("no", out.get(0).text);
        assertEquals(7.1, out.get(0).start, 1e-6);
        assertEquals(7.5, out.get(0).end, 1e-6);
    }

    @Test
    public void twoListensAgreeOnTheSameWordOrOneLetterApart() {
        List<TimedWords.Word> none = new ArrayList<>();
        assertTrue(MissedSpeech.alike(Collections.singletonList(word("No.", 1, 1.2)), Collections.singletonList(word("no", 1, 1.2))));
        assertTrue(MissedSpeech.alike(Collections.singletonList(word("seven", 1, 1.2)), Collections.singletonList(word("sevens", 1, 1.2))));
        assertTrue(MissedSpeech.alike(Collections.singletonList(word("seven", 1, 1.2)), Collections.singletonList(word("sever", 1, 1.2))));
        assertTrue(!MissedSpeech.alike(Collections.singletonList(word("no", 1, 1.2)), Collections.singletonList(word("now", 1, 1.2))));
        assertTrue(!MissedSpeech.alike(Collections.singletonList(word("seven", 1, 1.2)), Collections.singletonList(word("severe", 1, 1.2))));
        assertTrue(!MissedSpeech.alike(none, none));
        assertTrue(!MissedSpeech.alike(none, Collections.singletonList(word("no", 1, 1.2))));
    }

    private static int countNonZero(float[] x) {
        int n = 0;
        for (float v : x) if (v != 0) n++;
        return n;
    }

    @Test
    public void foundWordsJoinTheOthersInOrder() {
        List<TimedWords.Word> all = MissedSpeech.join(Arrays.asList(word("a", 1, 2), word("c", 6, 7)), Collections.singletonList(word("b", 4, 5)));
        assertEquals("b", all.get(1).text);
    }
}
