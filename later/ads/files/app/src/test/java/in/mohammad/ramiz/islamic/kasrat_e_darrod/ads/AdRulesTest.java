package in.mohammad.ramiz.islamic.kasrat_e_darrod.ads;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Before;
import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;

public class AdRulesTest {

    private AdRules rules;

    @Before
    public void read() throws Exception {
        String list = new String(Files.readAllBytes(Paths.get("src/main/res/raw/ad_words.txt")), StandardCharsets.UTF_8);
        rules = new AdRules(list, Arrays.asList("Badword", "free gift*"));
    }

    @Test
    public void whatIsNeverShown() {
        assertEquals("betting", rules.broken("Play Rummy, Win Real Cash!"));
        assertEquals("betting", rules.broken("BetWay: India's no. 1"));
        assertEquals("betting", rules.broken("ऑनलाइन सट्टा खेलें"));
        assertEquals("betting", rules.broken("پیسے جیتیں ابھی"));
        assertEquals("trading", rules.broken("Learn F&O trading"));
        assertEquals("trading", rules.broken("Buy Bitcoin in 1 minute"));
        assertEquals("trading", rules.broken("शेयर बाज़ार सीखें"));
        assertEquals("dating", rules.broken("Meet singles near you"));
        assertEquals("dating", rules.broken("ڈیٹنگ ایپ"));
        assertEquals("vulgar", rules.broken("SEXY stories"));
        assertEquals("easy_money", rules.broken("Ghar baithe kamao 5000"));
        assertEquals("loans", rules.broken("Instant loans in 5 min"));
    }

    @Test
    public void ordinaryOnesPass() {
        assertNull(rules.broken("Test Ad : Flood-It!", "Install Flood-It App for free! Free Popular Casual Game", "Install", null, "Google Play"));
        assertNull(rules.broken("Fresh Ajwa dates, delivered", "Better taste. Alphabet toys for children."));
        assertNull(rules.broken("बच्चों के लिए किताबें", "घर पर मुफ़्त डिलीवरी"));
        assertNull(rules.broken("بچوں کی کتابیں", "گھر پر مفت ڈیلیوری"));
    }

    @Test
    public void tricksDontHelp() {
        assertEquals("betting", rules.broken("C\u200Basino night"));                 // an invisible mark inside
        assertEquals("trading", rules.broken("كرپٹو"));                             // Arabic kaf for the Urdu one
        assertEquals("language", rules.broken("казино"));
        assertEquals("language", rules.broken("ஆன்லைன்"));
    }

    @Test
    public void wordsFromTheServer() {
        assertEquals("server", rules.broken("A badword here"));
        assertEquals("server", rules.broken("Free gifts today"));
    }
}
