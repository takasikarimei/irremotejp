package jp.irremotejp.app;

import java.util.ArrayList;
import java.util.List;

/**
 * エアコン用コード生成。エアコンは「運転状態一式＋チェックサム」を毎回送る方式。
 * 公開されている解析資料で形式が確認できたメーカーのみ実装する。
 * リモコン系列・機種により効かない場合がある。
 */
public final class Ac {
    private Ac() {}

    public static final int MODE_AUTO = 0;
    public static final int MODE_COOL = 1;
    public static final int MODE_HEAT = 2;
    public static final int MODE_DRY = 3;
    public static final int MODE_FAN = 4;
    public static final String[] MODE_NAMES = {"自動", "冷房", "暖房", "除湿", "送風"};

    public static final int FAN_AUTO = 0;
    public static final int FAN_LOW = 1;
    public static final int FAN_MID = 2;
    public static final int FAN_HIGH = 3;
    public static final String[] FAN_NAMES = {"自動", "弱", "中", "強"};

    public static final class Maker {
        public final String id, name, note;
        public final boolean supported;
        Maker(String id, String name, boolean supported, String note) {
            this.id = id; this.name = name; this.supported = supported; this.note = note;
        }
    }

    public static List<Maker> makers() {
        List<Maker> l = new ArrayList<>();
        l.add(new Maker("daikin", "ダイキン", true,
                "ARC433系などの3フレーム形式（確度：中）。リモコン系列により効かない場合あり"));
        l.add(new Maker("panasonic_ac", "パナソニック", true,
                "27バイト状態フレーム形式（確度：中）。機種により効かない場合あり"));
        l.add(new Maker("mitsubishi", "三菱電機", true,
                "144bit状態フレーム形式・実験的（確度：中）。三菱重工は別方式で未対応"));
        l.add(new Maker("hitachi_ac", "日立", false,
                "未対応：複数系統あり、確度の高い形式を確認できていないため"));
        l.add(new Maker("sharp_ac", "シャープ", false,
                "未対応：機種差が大きく、確度の高い形式を確認できていないため"));
        l.add(new Maker("toshiba_ac", "東芝", false,
                "未対応：確度の高い形式を確認できていないため"));
        l.add(new Maker("fujitsu_ac", "富士通ゼネラル", false,
                "未対応：確度の高い形式を確認できていないため"));
        return l;
    }

    private static int checksum(int[] bytes, int from, int toExclusive) {
        int s = 0;
        for (int i = from; i < toExclusive; i++) s += bytes[i] & 0xFF;
        return s & 0xFF;
    }

    /** 送信パターンを返す。未対応メーカーは null。carrier は全て 38kHz 想定。 */
    public static int[] pattern(String makerId, boolean power, int mode, int tempC, int fan) {
        switch (makerId) {
            case "daikin": return daikin(power, mode, tempC, fan);
            case "panasonic_ac": return panasonic(power, mode, tempC, fan);
            case "mitsubishi": return mitsubishi(power, mode, tempC, fan);
            default: return null;
        }
    }

    // ダイキン: 8+8+19バイトの3フレーム。家製協タイミング。
    private static int[] daikin(boolean power, int mode, int tempC, int fan) {
        int modeCode;
        switch (mode) {
            case MODE_DRY: modeCode = 2; break;
            case MODE_COOL: modeCode = 3; break;
            case MODE_HEAT: modeCode = 4; break;
            case MODE_FAN: modeCode = 6; break;
            default: modeCode = 0; break;
        }
        int[] f1 = {0x11, 0xDA, 0x27, 0x00, 0xC5, 0x00, 0x00, 0};
        f1[7] = checksum(f1, 0, 7);
        int[] f2 = {0x11, 0xDA, 0x27, 0x00, 0x42, 0x00, 0x00, 0};
        f2[7] = checksum(f2, 0, 7);
        int fanNibble = fan == FAN_AUTO ? 0xA : (fan + 2); // 弱3 中4? 公開資料では3〜7が段階
        if (fan == FAN_MID) fanNibble = 5;
        if (fan == FAN_HIGH) fanNibble = 7;
        int tempByte = mode == MODE_DRY ? 0xC0 : clamp(tempC, 10, 32) * 2;
        int[] f3 = {0x11, 0xDA, 0x27, 0x00, 0x00,
                (modeCode << 4) | 0x08 | (power ? 1 : 0),
                tempByte, 0x00, fanNibble << 4,
                0x00, 0x00, 0x06, 0x60, 0x00, 0x00, 0xC1, 0x80, 0x00, 0};
        f3[18] = checksum(f3, 0, 18);
        List<int[]> frames = new ArrayList<>();
        frames.add(f1); frames.add(f2); frames.add(f3);
        return Ir.aehaFrames(frames, 29000);
    }

    // パナソニック: 8+19バイト。チェックサムは後半フレーム内。
    private static int[] panasonic(boolean power, int mode, int tempC, int fan) {
        int modeCode;
        switch (mode) {
            case MODE_DRY: modeCode = 2; break;
            case MODE_COOL: modeCode = 3; break;
            case MODE_HEAT: modeCode = 4; break;
            case MODE_FAN: modeCode = 6; break;
            default: modeCode = 0; break;
        }
        int fanNibble = fan == FAN_AUTO ? 0xA : (fan == FAN_LOW ? 3 : fan == FAN_MID ? 5 : 7);
        int[] all = {
                0x02, 0x20, 0xE0, 0x04, 0x00, 0x00, 0x00, 0x06,
                0x02, 0x20, 0xE0, 0x04, 0x00,
                (modeCode << 4) | 0x08 | (power ? 1 : 0),
                clamp(tempC, 16, 30) * 2,
                0x80, (fanNibble << 4) | 0x0F,
                0x00, 0x00, 0x06, 0x60, 0x00, 0x00, 0x80, 0x00, 0x06, 0};
        all[26] = checksum(all, 8, 26);
        int[] f1 = new int[8];
        int[] f2 = new int[19];
        System.arraycopy(all, 0, f1, 0, 8);
        System.arraycopy(all, 8, f2, 0, 19);
        List<int[]> frames = new ArrayList<>();
        frames.add(f1); frames.add(f2);
        return Ir.aehaFrames(frames, 10000);
    }

    // 三菱電機: 18バイトを2回送信。実験的。
    private static int[] mitsubishi(boolean power, int mode, int tempC, int fan) {
        int modeByte, companion;
        switch (mode) {
            case MODE_HEAT: modeByte = 0x08; companion = 0x30; break;
            case MODE_DRY: modeByte = 0x10; companion = 0x32; break;
            case MODE_COOL: modeByte = 0x18; companion = 0x36; break;
            case MODE_FAN: modeByte = 0x38; companion = 0x36; break;
            default: modeByte = 0x20; companion = 0x36; break;
        }
        int fanBits = fan == FAN_AUTO ? 0 : fan; // 弱1 中2 強3
        int[] f = {0x23, 0xCB, 0x26, 0x01, 0x00,
                power ? 0x20 : 0x00, modeByte, clamp(tempC, 16, 31) - 16,
                companion, 0x40 | fanBits,
                0, 0, 0, 0, 0, 0, 0, 0};
        f[17] = checksum(f, 0, 17);
        List<int[]> frames = new ArrayList<>();
        frames.add(f); frames.add(f.clone());
        return Ir.aehaFrames(frames, 17000);
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
