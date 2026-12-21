import com.kherio.urlsentinel.TrackerCleaner;

/** Plain-JVM check: javac -d /tmp/out src/com/kherio/urlsentinel/TrackerCleaner.java check/TrackerCleanerCheck.java && java -cp /tmp/out TrackerCleanerCheck */
public class TrackerCleanerCheck {
    static int fails = 0;

    static void eq(String in, String expected) {
        String got = TrackerCleaner.clean(in);
        if (!expected.equals(got)) {
            fails++;
            System.out.println("FAIL " + in + "\n  expected " + expected + "\n  got      " + got);
        }
    }

    public static void main(String[] a) {
        eq("https://example.com/?utm_source=a&utm_medium=b", "https://example.com/");
        eq("https://example.com/p?id=7&utm_source=a&fbclid=x#top", "https://example.com/p?id=7#top");
        eq("https://example.com/p?id=7&q=a%26b", "https://example.com/p?id=7&q=a%26b");
        eq("https://example.com/p?ref=home&source=x&s=1&t=2", "https://example.com/p?ref=home&source=x&s=1&t=2");
        eq("https://youtu.be/abc?si=XYZ&t=42", "https://youtu.be/abc?t=42");
        eq("https://www.youtube.com/watch?v=abc&feature=share&list=PL1", "https://www.youtube.com/watch?v=abc&list=PL1");
        eq("https://x.com/user/status/1?s=20&t=abc", "https://x.com/user/status/1");
        eq("https://x.com/search?s=typed&q=a", "https://x.com/search?s=typed&q=a");
        eq("https://open.spotify.com/track/1?si=abc", "https://open.spotify.com/track/1");
        eq("https://www.amazon.es/Some-Item/dp/B000/ref=sr_1_1?crid=1&keywords=a&qid=2&sr=8-1&th=1&tag=aff-21",
                "https://www.amazon.es/Some-Item/dp/B000?th=1&tag=aff-21");
        eq("https://www.amazon.es/s?k=cable&crid=1&ref=nb_sb", "https://www.amazon.es/s?k=cable&crid=1");
        eq("https://www.google.com/search?q=hola&ei=1&ved=2&sxsrf=3", "https://www.google.com/search?q=hola");
        eq("https://notgoogle.com/search?q=a&ei=1", "https://notgoogle.com/search?q=a&ei=1");
        eq("https://evil-youtube.com/watch?si=1", "https://evil-youtube.com/watch?si=1");
        eq("https://example.com/?a=1;b=2", "https://example.com/?a=1;b=2");
        eq("javascript:alert(1)", "javascript:alert(1)");
        eq("https://example.com/a b?utm_source=x", "https://example.com/a b?utm_source=x");
        String t = TrackerCleaner.cleanText("Mira (https://example.com/a?utm_source=x). Y https://example.com/b?x=1&gclid=2!");
        if (!"Mira (https://example.com/a). Y https://example.com/b?x=1!".equals(t)) {
            fails++;
            System.out.println("FAIL cleanText: " + t);
        }
        System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
