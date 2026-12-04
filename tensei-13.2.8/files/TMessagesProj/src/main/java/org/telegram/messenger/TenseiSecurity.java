package org.telegram.messenger;

import java.nio.charset.StandardCharsets;

public class TenseiSecurity {

    private static boolean nativeLoaded = false;

    static {
        try {
            System.loadLibrary("tensei");
            nativeLoaded = true;
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }

    private static native int nativeGetAppId();
    private static native String nativeGetAppHash();
    private static native String nativeGetPollinationsKey();
    private static native String nativeGetKiloUrl();
    private static native String nativeGetLanguageToolUrl();
    private static native String nativeGetYoutubePlayerUrl();
    private static native String nativeGetTikwmUrl();
    private static native String nativeGetDeveloperUsername();
    private static native String nativeGetChannelLink();
    private static native String nativeGetAiModel(int index);
    private static native String nativeGetSearchEngineUrl(int index);
    private static native String nativeGetCounterUrl();

    // TenSeiGram API credentials - the project's own pair, registered for
    // TenSeiGram at https://my.telegram.org.
    //
    // History (GitHub issue #1 - "can't join groups or channels"): this app
    // originally shipped a widely published third-party api_id/api_hash.
    // Those credentials are pasted all over public repos and scripts, so
    // Telegram's server-side anti-abuse system treats that api_id as
    // published/abused and refuses channels.joinChannel /
    // messages.importChatInvite with CHANNELS_TOO_MUCH for every account,
    // no matter how few groups the account actually joined. v13.2.2
    // switched to the shared open-source credentials from the public
    // Telegram source; joins worked again, but that pair is shared by
    // countless apps, so Telegram rate-limits login attempts made with
    // it. The durable fix is the one every established client uses: ship
    // the project's own registered credentials - APP_ID / APP_HASH below.
    // NOTE: changing the api_id invalidates existing login sessions, so
    // users sign in once more after updating.
    public static final int APP_ID = 35289065;
    public static final String APP_HASH = "5183fc2f9dfbeaf238f162e3419e02b2";

    // Pollinations API key, used only as a Bearer token on requests to the
    // current API (gen.pollinations.ai) that powers the /aimode vision route:
    // anonymous access there is a one-request teaser, after which the service
    // requires a key, so without one a photo reply silently gets no answer.
    // SHIP-TIME INJECTION POINT: to ship a build with a key, replace this
    // constant AND re-encode FB_POLL below from it (same XOR schedule as
    // FB_HASH), and update ENC_POLL / _p in the native sources to match.
    // Empty = no key: requests go out anonymously, exactly as before.
    public static final String POLLINATIONS_KEY = "";

    private static final byte[] FB_HASH = new byte[] {(byte)0x6D, (byte)0x6E, (byte)0x5E, (byte)0x5E, (byte)0x12, (byte)0x18, (byte)0xB0, (byte)0xEF, (byte)0xA9, (byte)0xF3, (byte)0xF8, (byte)0xC7, (byte)0xC9, (byte)0xD2, (byte)0xDC, (byte)0xF3, (byte)0xFB, (byte)0xF7, (byte)0xB0, (byte)0xEC, (byte)0xD2, (byte)0xD9, (byte)0x97, (byte)0xCA, (byte)0x34, (byte)0x36, (byte)0x37, (byte)0x70, (byte)0x2C, (byte)0x11, (byte)0x48, (byte)0x03};
    private static final byte[] FB_POLL = new byte[] {};
    private static final byte[] FB_KILO = new byte[] {(byte)0x30, (byte)0x2B, (byte)0x12, (byte)0x1D, (byte)0x07, (byte)0x41, (byte)0xAD, (byte)0xA6, (byte)0xF1, (byte)0xE7, (byte)0xF7, (byte)0x8B, (byte)0xC7, (byte)0xDA, (byte)0xD6, (byte)0xAE, (byte)0xA6, (byte)0xA0, (byte)0xB2, (byte)0xB8, (byte)0x97, (byte)0xC5, (byte)0x91, (byte)0x96, (byte)0x6D, (byte)0x28, (byte)0x78, (byte)0x24, (byte)0x33, (byte)0x40, (byte)0x42, (byte)0x50, (byte)0x4C, (byte)0x10, (byte)0x25, (byte)0x22, (byte)0x39, (byte)0x2B, (byte)0x0E, (byte)0x0C, (byte)0x04, (byte)0x1E, (byte)0x11, (byte)0xEB, (byte)0xFF};
    private static final byte[] FB_LANG = new byte[] {(byte)0x30, (byte)0x2B, (byte)0x12, (byte)0x1D, (byte)0x07, (byte)0x41, (byte)0xAD, (byte)0xA6, (byte)0xF1, (byte)0xE7, (byte)0xF7, (byte)0x8B, (byte)0xC0, (byte)0xD2, (byte)0xD4, (byte)0xA6, (byte)0xBD, (byte)0xAE, (byte)0xB1, (byte)0xB8, (byte)0x90, (byte)0x84, (byte)0x9D, (byte)0x95, (byte)0x70, (byte)0x6B, (byte)0x7B, (byte)0x66, (byte)0x32, (byte)0x40, (byte)0x45, (byte)0x5C, (byte)0x17, (byte)0x49, (byte)0x74, (byte)0x62, (byte)0x37, (byte)0x33, (byte)0x07, (byte)0x0A, (byte)0x1B};
    private static final byte[] FB_YT = new byte[] {(byte)0x30, (byte)0x2B, (byte)0x12, (byte)0x1D, (byte)0x07, (byte)0x41, (byte)0xAD, (byte)0xA6, (byte)0xF3, (byte)0xF8, (byte)0xFC, (byte)0xC4, (byte)0xC0, (byte)0xC7, (byte)0x97, (byte)0xA3, (byte)0xA9, (byte)0xAC, (byte)0xBD, (byte)0xB8, (byte)0x8A, (byte)0x8F, (byte)0xDC, (byte)0x9A, (byte)0x61, (byte)0x69, (byte)0x67, (byte)0x7B, (byte)0x79, (byte)0x0D, (byte)0x5E, (byte)0x5E, (byte)0x57, (byte)0x53, (byte)0x35, (byte)0x62, (byte)0x35, (byte)0x2B, (byte)0x0B, (byte)0x46, (byte)0x1A, (byte)0x04, (byte)0x11, (byte)0xEB};
    private static final byte[] FB_TIK = new byte[] {(byte)0x30, (byte)0x2B, (byte)0x12, (byte)0x1D, (byte)0x07, (byte)0x41, (byte)0xAD, (byte)0xA6, (byte)0xE4, (byte)0xFE, (byte)0xF5, (byte)0xD2, (byte)0xC1, (byte)0x9D, (byte)0xD9, (byte)0xAE, (byte)0xA5, (byte)0xE0, (byte)0xB7, (byte)0xAD, (byte)0x8D, (byte)0xC4};
    private static final byte[] FB_DEV = new byte[] {(byte)0x18, (byte)0x38, (byte)0x03, (byte)0x19, (byte)0x00, (byte)0x13, (byte)0xE7, (byte)0xEF, (byte)0xF3, (byte)0xFC, (byte)0xF1, (byte)0xD0, (byte)0xD8, (byte)0xDC, (byte)0xDC, (byte)0xA9, (byte)0xAD, (byte)0xBD, (byte)0xB3, (byte)0xB8};
    private static final byte[] FB_CHAN = new byte[] {(byte)0x30, (byte)0x2B, (byte)0x12, (byte)0x1D, (byte)0x07, (byte)0x41, (byte)0xAD, (byte)0xA6, (byte)0xE4, (byte)0xB9, (byte)0xF3, (byte)0xC0, (byte)0x83, (byte)0xE7, (byte)0xDF, (byte)0xAF, (byte)0xBB, (byte)0xAA, (byte)0xBF, (byte)0x90, (byte)0x8B, (byte)0x8F, (byte)0x81};
    private static final byte[] FB_AI_0 = new byte[] {(byte)0x3F, (byte)0x2F, (byte)0x12, (byte)0x40, (byte)0x40, (byte)0x14, (byte)0xAF, (byte)0xE4, (byte)0xF9, (byte)0xF9, (byte)0xF7};
    private static final byte[] FB_AI_1 = new byte[] {(byte)0x3B, (byte)0x33, (byte)0x07, (byte)0x18, (byte)0x10, (byte)0x1E, (byte)0xAF, (byte)0xBA, (byte)0xBD, (byte)0xA2, (byte)0xB3, (byte)0xD6, (byte)0xC3, (byte)0xDD, (byte)0xD4, (byte)0xA4, (byte)0xBC, (byte)0xE2, (byte)0xE4, (byte)0xED, (byte)0xD6, (byte)0xDF, (byte)0xC3, (byte)0xC9, (byte)0x32, (byte)0x35};
    private static final byte[] FB_AI_2 = new byte[] {(byte)0x3F, (byte)0x3A, (byte)0x0B, (byte)0x04, (byte)0x1A, (byte)0x12, (byte)0xAF, (byte)0xB8, (byte)0xBE, (byte)0xA2, (byte)0xB3, (byte)0xC3, (byte)0xC0, (byte)0xD2, (byte)0xC9, (byte)0xA9, (byte)0xE5, (byte)0xA3, (byte)0xB7, (byte)0xA9, (byte)0x81, (byte)0x98, (byte)0x86};

    private static final byte[] FB_S_0 = new byte[] {(byte)0x30, (byte)0x2B, (byte)0x12, (byte)0x1D, (byte)0x07, (byte)0x41, (byte)0xAD, (byte)0xA6, (byte)0xE3, (byte)0xE2, (byte)0xF9, (byte)0xC2, (byte)0xC9, (byte)0xC0, (byte)0xCE, (byte)0xB0, (byte)0xBD, (byte)0xAA, (byte)0xA4, (byte)0xB4, (byte)0x81, (byte)0x98, (byte)0xDC, (byte)0x9E, (byte)0x6F, (byte)0x68, (byte)0x69, (byte)0x79, (byte)0x79, (byte)0x0D, (byte)0x49, (byte)0x5E, (byte)0x55, (byte)0x10, (byte)0x25, (byte)0x22, (byte)0x39, (byte)0x2B, (byte)0x0E, (byte)0x0C, (byte)0x04, (byte)0x12, (byte)0x51, (byte)0xF6, (byte)0xE9, (byte)0xF2, (byte)0xE8, (byte)0xC2, (byte)0xC0, (byte)0x90, (byte)0xD5, (byte)0xD1, (byte)0xAD, (byte)0xAE, (byte)0xBC, (byte)0xAD, (byte)0xDD, (byte)0x81, (byte)0x87, (byte)0x87, (byte)0x99, (byte)0x65, (byte)0x65, (byte)0x69, (byte)0x3E, (byte)0x6E, (byte)0x1B};
    private static final byte[] FB_S_1 = new byte[] {(byte)0x30, (byte)0x2B, (byte)0x12, (byte)0x1D, (byte)0x07, (byte)0x41, (byte)0xAD, (byte)0xA6, (byte)0xF1, (byte)0xE7, (byte)0xF7, (byte)0x8B, (byte)0xCE, (byte)0xDA, (byte)0xD4, (byte)0xA6, (byte)0xE6, (byte)0xAC, (byte)0xB9, (byte)0xB0, (byte)0xCB, (byte)0x84, (byte)0x81, (byte)0x93, (byte)0x73, (byte)0x68, (byte)0x60, (byte)0x3B, (byte)0x7D, (byte)0x50, (byte)0x5A, (byte)0x49, (byte)0x07, (byte)0x4E, (byte)0x33, (byte)0x28, (byte)0x26, (byte)0x22, (byte)0x5F};
    private static final byte[] FB_S_2 = new byte[] {(byte)0x30, (byte)0x2B, (byte)0x12, (byte)0x1D, (byte)0x07, (byte)0x41, (byte)0xAD, (byte)0xA6, (byte)0xF4, (byte)0xE2, (byte)0xFD, (byte)0xCE, (byte)0xC8, (byte)0xC6, (byte)0xD9, (byte)0xAA, (byte)0xAF, (byte)0xA0, (byte)0xF8, (byte)0xBE, (byte)0x8B, (byte)0x86, (byte)0xDD, (byte)0x98, (byte)0x63, (byte)0x28, (byte)0x31, (byte)0x64, (byte)0x21};
    private static final byte[] FB_S_3 = new byte[] {(byte)0x30, (byte)0x2B, (byte)0x12, (byte)0x1D, (byte)0x07, (byte)0x41, (byte)0xAD, (byte)0xA6, (byte)0xE3, (byte)0xF2, (byte)0xFF, (byte)0xD7, (byte)0xCF, (byte)0xDB, (byte)0x94, (byte)0xA3, (byte)0xBA, (byte)0xAE, (byte)0xA0, (byte)0xB8, (byte)0xCA, (byte)0x88, (byte)0x9D, (byte)0x94, (byte)0x2F, (byte)0x66, (byte)0x7E, (byte)0x7C, (byte)0x33, (byte)0x50, (byte)0x5F, (byte)0x56, (byte)0x5F, (byte)0x5A, (byte)0x35, (byte)0x39, (byte)0x6B, (byte)0x2A, (byte)0x5F};
    private static final byte[] FB_S_4 = new byte[] {(byte)0x30, (byte)0x2B, (byte)0x12, (byte)0x1D, (byte)0x07, (byte)0x41, (byte)0xAD, (byte)0xA6, (byte)0xF5, (byte)0xF9, (byte)0xB0, (byte)0xD2, (byte)0xC5, (byte)0xD8, (byte)0xD3, (byte)0xB1, (byte)0xAD, (byte)0xAB, (byte)0xBF, (byte)0xBC, (byte)0xCA, (byte)0x84, (byte)0x80, (byte)0x9E, (byte)0x2F, (byte)0x70, (byte)0x21, (byte)0x74, (byte)0x6C, (byte)0x4A, (byte)0x04, (byte)0x41, (byte)0x50, (byte)0x4F, (byte)0x79, (byte)0x2C, (byte)0x37, (byte)0x2F, (byte)0x0B, (byte)0x06, (byte)0x1E, (byte)0x4A, (byte)0x11, (byte)0xF5, (byte)0xE9, (byte)0xFD, (byte)0xE9, (byte)0xC4, (byte)0xC9, (byte)0xDD, (byte)0xD5, (byte)0xD5, (byte)0xE2, (byte)0xB8, (byte)0xB7, (byte)0xB8, (byte)0x92, (byte)0x84, (byte)0x86, (byte)0xC8};
    private static final byte[] FB_S_5 = new byte[] {(byte)0x30, (byte)0x2B, (byte)0x12, (byte)0x1D, (byte)0x07, (byte)0x41, (byte)0xAD, (byte)0xA6, (byte)0xF1, (byte)0xE7, (byte)0xF7, (byte)0x8B, (byte)0xDD, (byte)0xC4, (byte)0xDB, (byte)0xAF, (byte)0xBC, (byte)0xE1, (byte)0xB5, (byte)0xB2, (byte)0x89, (byte)0xC4, (byte)0x84, (byte)0xCA, (byte)0x2F, (byte)0x74, (byte)0x7B, (byte)0x72, (byte)0x7B, (byte)0x46, (byte)0x59, (byte)0x45, (byte)0x07, (byte)0x4E, (byte)0x7B};
    private static final byte[] FB_S_6 = new byte[] {(byte)0x30, (byte)0x2B, (byte)0x12, (byte)0x1D, (byte)0x07, (byte)0x41, (byte)0xAD, (byte)0xA6, (byte)0xE3, (byte)0xF2, (byte)0xFF, (byte)0xD7, (byte)0xCF, (byte)0xDB, (byte)0x94, (byte)0xB8, (byte)0xA9, (byte)0xA7, (byte)0xB9, (byte)0xB2, (byte)0xCA, (byte)0x88, (byte)0x9D, (byte)0x94, (byte)0x2F, (byte)0x74, (byte)0x7B, (byte)0x72, (byte)0x7B, (byte)0x0C, (byte)0x4D, (byte)0x5E, (byte)0x4B, (byte)0x4C, (byte)0x2F, (byte)0x3D, (byte)0x7B, (byte)0x3C, (byte)0x0D, (byte)0x1A, (byte)0x03, (byte)0x1E, (byte)0x0E, (byte)0xA8, (byte)0xF9, (byte)0xE0, (byte)0xB7, (byte)0xD4, (byte)0xDA, (byte)0xCE, (byte)0x99, (byte)0x82, (byte)0xAB, (byte)0xBE, (byte)0xA6, (byte)0xA9, (byte)0x95, (byte)0x93, (byte)0xD3, (byte)0x86, (byte)0x98, (byte)0x32, (byte)0x2C, (byte)0x72, (byte)0x77, (byte)0x72, (byte)0x4B, (byte)0x4C, (byte)0x5A, (byte)0x5F, (byte)0x7F};
    private static final byte[] FB_S_7 = new byte[] {(byte)0x30, (byte)0x2B, (byte)0x12, (byte)0x1D, (byte)0x07, (byte)0x41, (byte)0xAD, (byte)0xA6, (byte)0xE7, (byte)0xE0, (byte)0xE9, (byte)0x8B, (byte)0xDF, (byte)0xC7, (byte)0xDB, (byte)0xB3, (byte)0xBC, (byte)0xBF, (byte)0xB7, (byte)0xBA, (byte)0x81, (byte)0xC5, (byte)0x91, (byte)0x96, (byte)0x6D, (byte)0x28, (byte)0x7D, (byte)0x60, (byte)0x7B, (byte)0x44, (byte)0x4F, (byte)0x42, (byte)0x4C, (byte)0x56, (byte)0x29, (byte)0x23, (byte)0x27, (byte)0x64, (byte)0x13, (byte)0x54};
    private static final byte[] FB_S_8 = new byte[] {(byte)0x30, (byte)0x2B, (byte)0x12, (byte)0x1D, (byte)0x07, (byte)0x41, (byte)0xAD, (byte)0xA6, (byte)0xE7, (byte)0xE0, (byte)0xE9, (byte)0x8B, (byte)0xC1, (byte)0xDC, (byte)0xD0, (byte)0xA4, (byte)0xAD, (byte)0xA4, (byte)0xF8, (byte)0xBE, (byte)0x8B, (byte)0x86, (byte)0xDD, (byte)0x8A, (byte)0x65, (byte)0x66, (byte)0x7C, (byte)0x76, (byte)0x74, (byte)0x1C, (byte)0x5B, (byte)0x0C};
    private static final byte[] FB_CNT = new byte[] {(byte)0x30, (byte)0x2B, (byte)0x12, (byte)0x1D, (byte)0x4E, (byte)0x54, (byte)0xAD, (byte)0xBA, (byte)0xBD, (byte)0xA5, (byte)0xA9, (byte)0x88, (byte)0x9B, (byte)0x82, (byte)0x97, (byte)0xF3, (byte)0xFD, (byte)0xFD, (byte)0xF8, (byte)0xAE, (byte)0x97, (byte)0x87, (byte)0x9B, (byte)0x89, (byte)0x2E, (byte)0x6E, (byte)0x61, (byte)0x3A, (byte)0x79, (byte)0x0C, (byte)0x49, (byte)0x00, (byte)0x09, (byte)0x5E, (byte)0x25, (byte)0x2F, (byte)0x32, (byte)0x38, (byte)0x54, (byte)0x5E, (byte)0x11, (byte)0x47};

    private static String dec(byte[] data) {
        byte[] out = new byte[data.length];
        for (int i = 0; i < data.length; i++) {
            int k = (0x4B + (i * 7 + 13)) & 0xFF;
            out[i] = (byte) ((data[i] & 0xFF) ^ k);
        }
        return new String(out, StandardCharsets.UTF_8);
    }

    public static int getAppId() {
        // Deliberately NOT read from the native library: a prebuilt libtensei.so can
        // lag behind these constants until it is rebuilt from jni/ (see the note at
        // APP_ID). The Java constant is authoritative.
        return APP_ID;
    }

    public static String getAppHash() {
        // See getAppId() - the Java constant is authoritative, not the native value.
        return APP_HASH;
    }

    public static String getPollinationsKey() {
        // See getAppId() - the Java constant is authoritative, not the native value.
        return POLLINATIONS_KEY;
    }

    public static String getKiloUrl() {
        if (nativeLoaded) {
            try {
                return nativeGetKiloUrl();
            } catch (Throwable ignored) {}
        }
        return dec(FB_KILO);
    }

    public static String getLanguageToolUrl() {
        if (nativeLoaded) {
            try {
                return nativeGetLanguageToolUrl();
            } catch (Throwable ignored) {}
        }
        return dec(FB_LANG);
    }

    public static String getYoutubePlayerUrl() {
        if (nativeLoaded) {
            try {
                return nativeGetYoutubePlayerUrl();
            } catch (Throwable ignored) {}
        }
        return dec(FB_YT);
    }

    public static String getTikwmUrl() {
        if (nativeLoaded) {
            try {
                return nativeGetTikwmUrl();
            } catch (Throwable ignored) {}
        }
        return dec(FB_TIK);
    }

    public static String getDeveloperUsername() {
        if (nativeLoaded) {
            try {
                return nativeGetDeveloperUsername();
            } catch (Throwable ignored) {}
        }
        return dec(FB_DEV);
    }

    public static String getChannelLink() {
        if (nativeLoaded) {
            try {
                return nativeGetChannelLink();
            } catch (Throwable ignored) {}
        }
        return dec(FB_CHAN);
    }

    public static String getAiModel(int index) {
        if (nativeLoaded) {
            try {
                return nativeGetAiModel(index);
            } catch (Throwable ignored) {}
        }
        switch (index) {
            case 0: return dec(FB_AI_0);
            case 1: return dec(FB_AI_1);
            case 2: return dec(FB_AI_2);
            default: return dec(FB_AI_0);
        }
    }

    public static String getSearchEngineUrl(int index) {
        if (nativeLoaded) {
            try {
                return nativeGetSearchEngineUrl(index);
            } catch (Throwable ignored) {}
        }
        switch (index) {
            case 0: return dec(FB_S_0);
            case 1: return dec(FB_S_1);
            case 2: return dec(FB_S_2);
            case 3: return dec(FB_S_3);
            case 4: return dec(FB_S_4);
            case 5: return dec(FB_S_5);
            case 6: return dec(FB_S_6);
            case 7: return dec(FB_S_7);
            case 8: return dec(FB_S_8);
            default: return dec(FB_S_0);
        }
    }

    public static String getCounterUrl() {
        if (nativeLoaded) {
            try {
                return nativeGetCounterUrl();
            } catch (Throwable ignored) {}
        }
        return dec(FB_CNT);
    }
}
