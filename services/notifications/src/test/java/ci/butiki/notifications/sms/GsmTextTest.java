package ci.butiki.notifications.sms;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class GsmTextTest {

    @Test
    void gsmCharactersAreKept() {
        assertThat(GsmText.toGsm("Commande n° é è ù à ü Ç @ £ $")).isEqualTo("Commande n? é è ù à ü Ç @ £ $");
    }

    @Test
    void frenchCharactersOutsideTheAlphabetAreTransliterated() {
        assertThat(GsmText.toGsm("Fête à Côte d’Ivoire, ça « va » œuf…"))
                .isEqualTo("Fete à Cote d'Ivoire, ca \" va \" oeuf...");
        assertThat(GsmText.toGsm("ï î ô â ê û")).isEqualTo("i i o a e u");
    }

    @Test
    void unknownCharacterBecomesAQuestionMark() {
        assertThat(GsmText.toGsm("日本")).isEqualTo("??");
    }

    @Test
    void extensionCharactersCountDouble() {
        assertThat(GsmText.length("abc")).isEqualTo(3);
        assertThat(GsmText.length("5 € [a] {b} \\ ~ ^ |")).isEqualTo(19 + 9);
    }
}
