package com.kherio.urlsentinel;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Parcelable;
import android.util.Base64;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.UnsupportedEncodingException;
import java.util.ArrayList;
import java.util.List;

import static de.robv.android.xposed.XposedHelpers.findAndHookMethod;

import de.robv.android.xposed.IXposedHookZygoteInit;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XSharedPreferences;
import de.robv.android.xposed.XposedBridge;

public class UrlSentinel implements IXposedHookZygoteInit {
    private final static XSharedPreferences PREFS = new XSharedPreferences("com.kherio.urlsentinel");
    private final static boolean PREF_UNSHORTEN_URLS = PREFS.getBoolean("pref_unshorten_urls", true);

    private static boolean pref(String key, boolean def) {
        PREFS.reload();
        return PREFS.getBoolean(key, def);
    }

    private static final ArrayList<MaskHost> MASK_HOSTS = new ArrayList<>();

    static {
        MASK_HOSTS.add(new MaskHost("facebook.com", "/l.php", "u"));
        MASK_HOSTS.add(new MaskHost("link.tapatalk.com", null, "out"));
        MASK_HOSTS.add(new MaskHost("link2.tapatalk.com", null, "url"));
        MASK_HOSTS.add(new MaskHost("pt.tapatalk.com", "/redirect.php", "url"));
        MASK_HOSTS.add(new MaskHost("google.com", "/url/", "q"));
        MASK_HOSTS.add(new MaskHost("google.com", "/url", "url"));
        MASK_HOSTS.add(new MaskHost("vk.com", "/away.php", "to"));
        MASK_HOSTS.add(new MaskHost("click.linksynergy.com/", null, "RD_PARM1"));
        MASK_HOSTS.add(new MaskHost("youtube.com", "/attribution_link/", "u"));
        MASK_HOSTS.add(new MaskHost("youtube.com", "/attribution_link/", "a"));
        MASK_HOSTS.add(new MaskHost("m.scope.am", "/api/", "out"));
        MASK_HOSTS.add(new MaskHost("redirectingat.com", "/rewrite.php", "url"));
        MASK_HOSTS.add(new MaskHost("jdoqocy.com", null, "api"));
        MASK_HOSTS.add(new MaskHost("viglink.com", "/api/", "out"));
        MASK_HOSTS.add(new MaskHost("redirect.viglink.com", null, "out"));
        MASK_HOSTS.add(new MaskHost("getpocket.com", "/redirect/", "url"));
        MASK_HOSTS.add(new MaskHost("news.google.com", "/news/", "url"));
        MASK_HOSTS.add(new MaskHost("go.theregister.com", "/feed/", null));
        MASK_HOSTS.add(new MaskHost("securitylab.ru", "/bitrix/exturl.php", "goto"));
        MASK_HOSTS.add(new MaskHost("securitylab.ru", "/bitrix/rk.php", "goto"));
        MASK_HOSTS.add(new MaskHost("saviry.co", "/m", "u"));
        MASK_HOSTS.add(new MaskHost("ibnads.xl.co.id", "/ads-request", "a"));
        MASK_HOSTS.add(new MaskHost("googleadservices.com", "/pagead/aclk", "adurl"));

        // Special hosts below.
        MASK_HOSTS.add(new MaskHost("redd.it", null, null) {
            @Override
            public Uri unmaskLink(Uri url) {
                return url.buildUpon().authority("reddit.com").build();
            }
        });
        MASK_HOSTS.add(new MaskHost("mandrillapp.com", "track", "p") {
            @Override
            public Uri unmaskLink(Uri url) {
                String b64data = null;
                List pathSegments = url.getPathSegments();
                if (pathSegments == null) return url;
                if (pathSegments.size() > 0 && SEGMENT.equals(pathSegments.get(0)))
                    b64data = url.getQueryParameter(PARAMETER) + "==";
                if (b64data == null) return url;
                String unmaskedLink;
                try {
                    String b64Decoded = new String(Base64.decode(b64data, Base64.URL_SAFE), "UTF-8");
                    JSONObject jsonObject = new JSONObject(b64Decoded);
                    String p = jsonObject.getString("p");
                    JSONObject jsonObject2 = new JSONObject(p);
                    unmaskedLink = jsonObject2.getString("url");
                } catch (JSONException | UnsupportedEncodingException e) {
                    e.printStackTrace();
                    return url;
                }
                return MaskHost.parseUrl(url, unmaskedLink);
            }
        });
    }

    public void initZygote(StartupParam startupParam) throws Throwable {
        XC_MethodHook hook = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                Intent intent = (Intent) param.args[0];
                if (intent == null) return;

                String intentAction = intent.getAction();
                if (intentAction == null) return;

                // Shared text (and chooser wrappers around it): clean any URL inside the text.
                if (Intent.ACTION_SEND.equals(intentAction) || Intent.ACTION_CHOOSER.equals(intentAction)) {
                    if (pref("pref_clean_shared", true))
                        cleanSendIntent(intent);
                    return;
                }

                // We're only interested in ACTION_VIEW intents.
                if (!Intent.ACTION_VIEW.equals(intentAction))
                    return;

                // If the data isn't a URL (http/https) do nothing.
                Uri intentData = intent.getData();
                if (intentData == null || intentData.getHost() == null ||
                        !(intentData.toString().startsWith("http://") || intentData.toString().startsWith("https://")))
                    return;

                // Unmask the URL (nested masked URLs, too.)
                Uri unmaskedUrl = intentData;
                Uri finalUrl = unmaskedUrl;
                MaskHost maskHost = getMaskedUrlMaskHost(unmaskedUrl);
                while (maskHost != null) {
                    unmaskedUrl = maskHost.unmaskLink(unmaskedUrl);
                    if (unmaskedUrl.equals(finalUrl))
                        break;
                    finalUrl = unmaskedUrl;
                    maskHost = getMaskedUrlMaskHost(unmaskedUrl);
                }

                // A mask parameter must never turn an http(s) link into another scheme
                // (javascript:, intent:, file:...).
                String scheme = unmaskedUrl.getScheme();
                if (scheme == null || !(scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https")))
                    unmaskedUrl = intentData;

                // Strip tracking parameters.
                if (pref("pref_clean_trackers", true))
                    unmaskedUrl = Uri.parse(TrackerCleaner.clean(unmaskedUrl.toString()));

                // Does the URL need to be unshortened?
                // The hasExtra check is to check if the URL is sent from our own app after being
                // unshortened, so we,don't start an infinite loop.
                if (PREF_UNSHORTEN_URLS && !intent.hasExtra("urlsentinel") &&
                        unmaskedUrl.getHost() != null && RedirectHelper.isRedirect(unmaskedUrl.getHost())) {
                    // Have the shortened URL open with our activity. It'll be handled there.
                    intent.setComponent(ComponentName.unflattenFromString(
                            "com.kherio.urlsentinel/com.kherio.urlsentinel.Resolver"));
                }

                // We just set the intent's data to the unmasked URL. If this URL needs to be unshortened,
                // it'll open with our activity (since we explicitly set the component above) which
                // will unshorten it then send a new intent.
                intent.setDataAndType(unmaskedUrl, intent.getType());
            }
        };

        // Clean a single URL copied to the clipboard.
        try {
            findAndHookMethod(ClipboardManager.class, "setPrimaryClip", ClipData.class, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                    ClipData clip = (ClipData) param.args[0];
                    if (clip == null || clip.getItemCount() != 1) return;
                    ClipData.Item item = clip.getItemAt(0);
                    if (item.getHtmlText() != null || item.getUri() != null || item.getIntent() != null) return;
                    CharSequence text = item.getText();
                    if (text == null) return;
                    String original = text.toString().trim();
                    if (!TrackerCleaner.isSingleUrl(original) || !pref("pref_clean_clipboard", true)) return;
                    String cleaned = TrackerCleaner.clean(original);
                    if (cleaned.equals(original)) return;
                    param.args[0] = ClipData.newPlainText(clip.getDescription().getLabel(), cleaned);
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("UrlSentinel: could not hook clipboard: " + t);
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN) {
            findAndHookMethod("android.app.ContextImpl", null, "startActivity", Intent.class, Bundle.class, hook);
            findAndHookMethod(Activity.class, "startActivity", Intent.class, Bundle.class, hook);
        } else {
            findAndHookMethod("android.app.ContextImpl", null, "startActivity", Intent.class, hook);
            findAndHookMethod(Activity.class, "startActivity", Intent.class, hook);
        }
    }


    /**
     * Clean URLs inside the text of a SEND intent (or of the SEND intent wrapped by a chooser).
     */
    private static void cleanSendIntent(Intent intent) {
        if (Intent.ACTION_CHOOSER.equals(intent.getAction())) {
            Parcelable inner = intent.getParcelableExtra(Intent.EXTRA_INTENT);
            if (inner instanceof Intent) {
                cleanSendIntent((Intent) inner);
                intent.putExtra(Intent.EXTRA_INTENT, inner);
            }
            return;
        }
        if (!Intent.ACTION_SEND.equals(intent.getAction())) return;
        CharSequence text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
        if (text == null) return;
        String original = text.toString();
        String cleaned = TrackerCleaner.cleanText(original);
        if (!cleaned.equals(original))
            intent.putExtra(Intent.EXTRA_TEXT, cleaned);
    }

    /**
     * Return the appropriate MaskHost or null if the URL's host isn't a known URL masker.
     */
    public static MaskHost getMaskedUrlMaskHost(Uri uri) {
        String host = uri.getHost();
        if (host == null) return null;
        for (MaskHost maskHost : MASK_HOSTS) {
            if (TrackerCleaner.hostMatches(host, maskHost.URL)) {
                if (maskHost.SEGMENT == null) {
                    return maskHost;
                } else {
                    String path = uri.getPath();
                    if (path == null) return null;
                    if (path.length() > 0 && path.startsWith(maskHost.SEGMENT))
                        return maskHost;
                }
            }
        }
        return null;
    }
}
