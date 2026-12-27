package jp.irremotejp.app;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * テレビ用コード表。
 * 出典は公開資料（LIRC等の公開コード表、一般に知られたプロトコル仕様）に基づく。
 * 機種・世代により効かない場合がある。確度は note に明記する。
 */
public final class Codes {
    private Codes() {}

    public static final class TvMaker {
        public final String id;
        public final String name;
        public final String note; // 確度・注意
        public final int carrierHz;
        /** ボタン名 -> 送信パターン生成用コード値（プロトコルごとに意味が違う） */
        public final Map<String, Long> buttons = new LinkedHashMap<>();
        public final String protocol; // sirc / panasonic / nec / samsung / sharp
        public final int address;

        TvMaker(String id, String name, String protocol, int address, int carrierHz, String note) {
            this.id = id; this.name = name; this.protocol = protocol;
            this.address = address; this.carrierHz = carrierHz; this.note = note;
        }
        TvMaker btn(String label, long code) { buttons.put(label, code); return this; }
    }

    public static List<TvMaker> tvMakers() {
        List<TvMaker> list = new ArrayList<>();

        // ソニー SIRC 12bit, address=1 (確度: 高)
        TvMaker sony = new TvMaker("sony", "ソニー", "sirc", 1, 40000,
                "SIRC方式。多くのBRAVIAで共通の定番コード（確度：高）");
        sony.btn("電源", 0x15).btn("音量＋", 0x12).btn("音量－", 0x13)
            .btn("チャンネル＋", 0x10).btn("チャンネル－", 0x11)
            .btn("ミュート", 0x14).btn("入力切替", 0x25);
        for (int d = 1; d <= 9; d++) sony.btn(String.valueOf(d), d - 1);
        sony.btn("0", 9);
        list.add(sony);

        // パナソニック 家製協, メーカーコード 0x4004 (LIRC公開表に基づく。確度: 中〜高)
        TvMaker pana = new TvMaker("panasonic", "パナソニック", "panasonic", 0x4004, 37000,
                "家製協方式。公開コード表に基づく（確度：中〜高）。VIERAの世代により効かない場合あり");
        pana.btn("電源", 0x0100BCBDL).btn("音量＋", 0x01000405L).btn("音量－", 0x01008485L)
            .btn("チャンネル＋", 0x01002C2DL).btn("チャンネル－", 0x0100ACADL)
            .btn("ミュート", 0x01004C4DL).btn("入力切替", 0x0100A0A1L)
            .btn("メニュー", 0x01402362L).btn("戻る/終了", 0x01406322L);
        long[] panaDigits = {0x01009899L,0x01000809L,0x01008889L,0x01004849L,0x0100C8C9L,
                             0x01002829L,0x0100A8A9L,0x01006869L,0x0100E8E9L,0x01001819L};
        for (int d = 1; d <= 9; d++) pana.btn(String.valueOf(d), panaDigits[d]);
        pana.btn("0", panaDigits[0]);
        list.add(pana);

        // LG NEC アドレス0x20系 (確度: 中)
        TvMaker lgA = new TvMaker("lg_a", "LG（A系統）", "nec", 0x20, 38000,
                "NEC方式アドレス0x20系（確度：中）。効かない場合はB系統を試してください");
        lgA.btn("電源", 0x10).btn("音量＋", 0x40).btn("音量－", 0xC0)
           .btn("チャンネル＋", 0x00).btn("チャンネル－", 0x80)
           .btn("ミュート", 0x90).btn("入力切替", 0xD0);
        list.add(lgA);

        // LG NEC アドレス0x04系 (確度: 中)
        TvMaker lgB = new TvMaker("lg_b", "LG（B系統）", "nec", 0x04, 38000,
                "NEC方式アドレス0x04系・旧機種向け（確度：中）");
        lgB.btn("電源", 0x08).btn("音量＋", 0x02).btn("音量－", 0x03)
           .btn("チャンネル＋", 0x00).btn("チャンネル－", 0x01)
           .btn("ミュート", 0x09).btn("入力切替", 0x0B);
        list.add(lgB);

        // サムスン Samsung32 アドレス0x07 (確度: 高)
        TvMaker samsung = new TvMaker("samsung", "サムスン", "samsung", 0x07, 38000,
                "Samsung32方式の定番コード（確度：高）。Bluetoothリモコン機種でも本体が赤外線を受ける場合あり");
        samsung.btn("電源", 0x02).btn("音量＋", 0x07).btn("音量－", 0x0B)
               .btn("チャンネル＋", 0x12).btn("チャンネル－", 0x10)
               .btn("ミュート", 0x0F).btn("入力切替", 0x01);
        list.add(samsung);

        // シャープ (実験的: 公開されているOBC表に基づく)
        TvMaker sharp = new TvMaker("sharp", "シャープ（実験的）", "sharp", 1, 38000,
                "実験的対応。公開OBC表に基づくが実機未確認で、効かない可能性が高いです");
        sharp.btn("電源", 22).btn("音量＋", 20).btn("音量－", 21)
             .btn("チャンネル＋", 17).btn("チャンネル－", 18)
             .btn("ミュート", 23).btn("入力切替", 19).btn("メニュー", 32);
        list.add(sharp);

        // 日立 (実験的・一部ボタンのみ: LIRC公開表)
        TvMaker hitachi = new TvMaker("hitachi", "日立（実験的・一部）", "nec", 0x0A, 38000,
                "実験的対応。公開コード表で確認できたボタンのみ（確度：低〜中）");
        hitachi.btn("電源", 0xE8).btn("音量＋", 0x48).btn("音量－", 0xA8)
               .btn("入力切替", 0x90);
        list.add(hitachi);

        return list;
    }

    public static int[] tvPattern(TvMaker maker, long code) {
        switch (maker.protocol) {
            case "sirc": return Ir.sirc((int) code, maker.address);
            case "panasonic": return Ir.panasonicTv(maker.address, code);
            case "samsung": return Ir.samsung(maker.address, (int) code);
            case "sharp": return Ir.sharpTv(maker.address, (int) code);
            case "nec":
            default: return Ir.nec(maker.address, (int) code);
        }
    }
}
