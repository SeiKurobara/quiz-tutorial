package com.devlearn.ui;

import org.junit.jupiter.api.Test;
import javax.sound.sampled.AudioSystem;
import java.util.HashSet;
import static org.assertj.core.api.Assertions.assertThat;

class EnglishAudioTest {
    @Test void everyNumberHasTwoDecodableNonSilentRecordingsAndAnUnambiguousAnswer() throws Exception {
        var session = new EnglishAudioDialog.Session();
        var seen = new HashSet<String>();
        for (int i = 0; i < 5; i++) {
            var word = session.current();
            assertThat(word.matches(" " + word.word().toUpperCase(java.util.Locale.ROOT) + " ")).isTrue();
            assertThat(word.matches("")).isFalse();
            for (int n = 1; n <= 5; n++) assertThat(word.matches("" + n)).isEqualTo(n == word.digit());
            for (int voice = 0; voice < 2; voice++) {
                String path = word.resource(voice);
                assertThat(seen.add(path)).isTrue();
                assertThat(path).startsWith("/audio/english/" + word.digit() + "_");
                try (var stream = AudioSystem.getAudioInputStream(getClass().getResource(path))) {
                    assertThat(stream.getFormat().getChannels()).isOne();
                    assertThat(stream.getFormat().getSampleSizeInBits()).isEqualTo(16);
                    assertThat(stream.getFormat().getSampleRate()).isEqualTo(8000f);
                    var bytes = stream.readAllBytes();
                    assertThat(bytes.length).isGreaterThan(800);
                    assertThat(bytes).isNotEqualTo(new byte[bytes.length]);
                }
            }
            session.next();
        }
        assertThat(session.current()).isNotNull();
    }
}
