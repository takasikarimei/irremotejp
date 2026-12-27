package jp.irremotejp.app;

import android.content.Context;
import android.hardware.ConsumerIrManager;
import java.util.ArrayList;
import java.util.List;

/** 赤外線プロトコルのパターン生成と送信。パターンはマイクロ秒の mark/space 交互配列。 */
public final class Ir {
    private Ir() {}

    public static ConsumerIrManager manager(Context c) {
        return (ConsumerIrManager) c.getSystemService(Context.CONSUMER_IR_SERVICE);
    }

    public static boolean hasEmitter(Context c) {
        ConsumerIrManager m = manager(c);
        return m != null && m.hasIrEmitter();
    }

    public static String carrierInfo(Context c) {
        ConsumerIrManager m = manager(c);
        if (m == null || !m.hasIrEmitter()) return "赤外線なし";
        ConsumerIrManager.CarrierFrequencyRange[] r = m.getCarrierFrequencies();
        if (r == null || r.length == 0) return "対応周波数不明";
        StringBuilder sb = new StringBuilder();
        for (ConsumerIrManager.CarrierFrequencyRange x : r) {
            if (sb.length() > 0) sb.append(" / ");
            sb.append(x.getMinFrequency() / 1000).append("〜")
              .append(x.getMaxFrequency() / 1000).append("kHz");
        }
        return sb.toString();
    }

    /** 送信はブロッキングするので別スレッドで呼ぶこと。 */
    public static boolean transmit(Context c, int carrierHz, int[] pattern) {
        ConsumerIrManager m = manager(c);
        if (m == null || !m.hasIrEmitter()) return false;
        try {
            m.transmit(carrierHz, pattern);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    static final class PatternBuilder {
        final List<Integer> p = new ArrayList<>();
        PatternBuilder mark(int us) { p.add(us); return this; }
        PatternBuilder space(int us) { p.add(us); return this; }
        /** 直前が space なら加算、mark なら新規 space。フレーム間ギャップ用。 */
        PatternBuilder gap(int us) {
            if (p.size() % 2 == 0 && !p.isEmpty()) {
                p.set(p.size() - 1, p.get(p.size() - 1) + us);
            } else {
                p.add(us);
            }
            return this;
        }
        int[] build() {
            int[] a = new int[p.size()];
            for (int i = 0; i < a.length; i++) a[i] = p.get(i);
            return a;
        }
    }

    private static void bitsLsb(PatternBuilder b, long value, int nBits,
                                int mark, int zeroSpace, int oneSpace) {
        for (int i = 0; i < nBits; i++) {
            b.mark(mark).space(((value >> i) & 1L) != 0 ? oneSpace : zeroSpace);
        }
    }

    private static void bitsMsb(PatternBuilder b, long value, int nBits,
                                int mark, int zeroSpace, int oneSpace) {
        for (int i = nBits - 1; i >= 0; i--) {
            b.mark(mark).space(((value >> i) & 1L) != 0 ? oneSpace : zeroSpace);
        }
    }

    /** NEC: addr, ~addr, cmd, ~cmd (LSB first, 38kHz) */
    public static int[] nec(int address, int command) {
        PatternBuilder b = new PatternBuilder();
        b.mark(9000).space(4500);
        bitsLsb(b, address & 0xFF, 8, 560, 560, 1690);
        bitsLsb(b, (~address) & 0xFF, 8, 560, 560, 1690);
        bitsLsb(b, command & 0xFF, 8, 560, 560, 1690);
        bitsLsb(b, (~command) & 0xFF, 8, 560, 560, 1690);
        b.mark(560);
        return b.build();
    }

    /** Samsung32: addr, addr, cmd, ~cmd (LSB first, 38kHz) */
    public static int[] samsung(int address, int command) {
        PatternBuilder b = new PatternBuilder();
        b.mark(4500).space(4500);
        bitsLsb(b, address & 0xFF, 8, 560, 560, 1690);
        bitsLsb(b, address & 0xFF, 8, 560, 560, 1690);
        bitsLsb(b, command & 0xFF, 8, 560, 560, 1690);
        bitsLsb(b, (~command) & 0xFF, 8, 560, 560, 1690);
        b.mark(560);
        return b.build();
    }

    /** Sony SIRC 12bit: command 7bit + address 5bit (LSB first, 40kHz)。3回繰り返す。 */
    public static int[] sirc(int command, int address) {
        PatternBuilder b = new PatternBuilder();
        for (int rep = 0; rep < 3; rep++) {
            if (rep > 0) b.gap(20000);
            b.mark(2400).space(600);
            long v = (command & 0x7F) | ((long) (address & 0x1F) << 7);
            for (int i = 0; i < 12; i++) {
                b.mark(((v >> i) & 1L) != 0 ? 1200 : 600).space(600);
            }
        }
        return b.build();
    }

    /**
     * 家製協(AEHA)形式でバイト列を送る。各バイト LSB first。
     * エアコン等の状態フレーム（公開解析でバイト列がそのまま示される形式）用。
     */
    public static int[] aehaFrames(List<int[]> frames, int frameGapUs) {
        PatternBuilder b = new PatternBuilder();
        boolean first = true;
        for (int[] frame : frames) {
            if (!first) b.gap(frameGapUs);
            first = false;
            b.mark(3400).space(1700);
            for (int by : frame) {
                bitsLsb(b, by & 0xFF, 8, 425, 425, 1275);
            }
            b.mark(425);
        }
        return b.build();
    }

    /**
     * パナソニックTV用: メーカーコード16bit + コマンド32bit を MSB first で送る家製協形式。
     * (LIRC の pre_data=0x4004 / codes 表記に合わせた実装。機種により効かない場合あり)
     */
    public static int[] panasonicTv(int manufacturer, long command) {
        PatternBuilder b = new PatternBuilder();
        b.mark(3456).space(1728);
        bitsMsb(b, manufacturer & 0xFFFF, 16, 432, 432, 1296);
        bitsMsb(b, command & 0xFFFFFFFFL, 32, 432, 432, 1296);
        b.mark(432);
        return b.build();
    }

    /**
     * シャープTV用 (実験的): アドレス5bit + コマンド8bit + 拡張/チェック2bit を
     * LSB first で送り、反転フレームを続ける形式。
     */
    public static int[] sharpTv(int address, int command) {
        PatternBuilder b = new PatternBuilder();
        for (int rep = 0; rep < 2; rep++) {
            if (rep > 0) b.gap(40000);
            boolean inv = rep == 1;
            int addr = inv ? (~address & 0x1F) : (address & 0x1F);
            int cmd = inv ? (~command & 0xFF) : (command & 0xFF);
            // 拡張ビット=1, チェックビット=0（反転フレームでは逆）
            long v = addr | ((long) cmd << 5) | ((long) (inv ? 0b10 : 0b01) << 13);
            for (int i = 0; i < 15; i++) {
                b.mark(264).space(((v >> i) & 1L) != 0 ? 1760 : 680);
            }
            b.mark(264);
        }
        return b.build();
    }
}
