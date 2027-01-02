package app.shizutalk.transcription;

import java.io.File;
import java.io.IOException;
import java.util.List;

final class TwoSides {
    final List<TimedWords.Word> mine;
    final List<TimedWords.Word> theirs;

    private TwoSides(List<TimedWords.Word> mine, List<TimedWords.Word> theirs) {
        this.mine = mine;
        this.theirs = theirs;
    }

    static TwoSides transcribe(File root, File audio, SpeechPack pack, String names, SpeechEngine.Analysis mine, boolean[] mineMuted,
                               SpeechEngine.Analysis theirs, boolean[] theirsMuted, Crosstalk.Echo echo, SpeechEngine.Job first, SpeechEngine.Job second)
            throws IOException {
        boolean[] mineVoice = MissedSpeech.voice(mine.energy, mine.frames, mineMuted);
        boolean[] theirsVoice = MissedSpeech.voice(theirs.energy, theirs.frames, theirsMuted);
        List<TimedWords.Word> me, them;
        if (count(mineVoice) >= count(theirsVoice)) {
            me = SpeechEngine.transcribe(root, audio, 0, pack, names, first, mine, mineMuted, theirsVoice, false);
            them = SpeechEngine.transcribe(root, audio, 1, pack, names, second, theirs, theirsMuted, mineVoice, MissedSpeech.spokenLatin(me));
        } else {
            them = SpeechEngine.transcribe(root, audio, 1, pack, names, first, theirs, theirsMuted, mineVoice, false);
            me = SpeechEngine.transcribe(root, audio, 0, pack, names, second, mine, mineMuted, theirsVoice, MissedSpeech.spokenLatin(them));
        }
        return new TwoSides(
                SideCopy.without(me, mine.energy, mine.frames, them, theirs.energy, theirs.frames, echo != null && echo.intoMine ? echo : null),
                SideCopy.without(them, theirs.energy, theirs.frames, me, mine.energy, mine.frames, echo != null && !echo.intoMine ? echo : null));
    }

    private static int count(boolean[] voice) {
        int n = 0;
        for (boolean v : voice) if (v) n++;
        return n;
    }
}
