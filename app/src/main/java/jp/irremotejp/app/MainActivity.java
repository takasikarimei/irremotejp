package jp.irremotejp.app;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Vibrator;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {
    private static final int BG = 0xFF101418;
    private static final int CARD = 0xFF1B2530;
    private static final int ACCENT = 0xFFFF8A3D;
    private static final int TEXT = 0xFFF2F5F7;
    private static final int SUB = 0xFFA8B3BA;

    private SharedPreferences prefs;
    private LinearLayout content;
    private TextView status;
    private String tab = "tv";

    // TV state
    private Codes.TvMaker tvMaker;
    // AC state
    private Ac.Maker acMaker;
    private boolean acPower = true;
    private int acMode = Ac.MODE_COOL;
    private int acTemp = 26;
    private int acFan = Ac.FAN_AUTO;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("irremotejp", MODE_PRIVATE);
        acTemp = prefs.getInt("ac_temp", 26);
        acMode = prefs.getInt("ac_mode", Ac.MODE_COOL);
        acFan = prefs.getInt("ac_fan", Ac.FAN_AUTO);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);

        TextView title = new TextView(this);
        title.setText("万能リモコンJP");
        title.setTextColor(TEXT);
        title.setTextSize(24);
        title.setPadding(dp(16), dp(16), dp(16), dp(4));
        root.addView(title);

        status = new TextView(this);
        status.setTextSize(13);
        status.setPadding(dp(16), 0, dp(16), dp(8));
        root.addView(status);
        updateStatus();

        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setPadding(dp(8), 0, dp(8), dp(8));
        tabs.addView(tabButton("テレビ", "tv"));
        tabs.addView(tabButton("エアコン", "ac"));
        tabs.addView(tabButton("カスタム", "custom"));
        tabs.addView(tabButton("ヘルプ", "help"));
        root.addView(tabs);

        ScrollView scroll = new ScrollView(this);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(4), dp(16), dp(24));
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
        showTab(prefs.getString("tab", "tv"));
    }

    private void updateStatus() {
        if (Ir.hasEmitter(this)) {
            status.setText("赤外線あり（" + Ir.carrierInfo(this) + "）　スマホの上部を機器に向けてください");
            status.setTextColor(0xFF7BD88A);
        } else {
            status.setText("この端末には赤外線がありません。赤外線（IRブラスター）搭載端末でのみ使えます");
            status.setTextColor(0xFFFF6B6B);
        }
    }

    private Button tabButton(String label, final String id) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showTab(id); }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(dp(4), 0, dp(4), 0);
        b.setLayoutParams(lp);
        return b;
    }

    private void showTab(String id) {
        tab = id;
        prefs.edit().putString("tab", id).apply();
        content.removeAllViews();
        if ("ac".equals(id)) buildAc();
        else if ("custom".equals(id)) buildCustom();
        else if ("help".equals(id)) buildHelp();
        else buildTv();
    }

    // ---------- 共通部品 ----------
    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    private TextView label(String s, int size, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setPadding(0, dp(8), 0, dp(4));
        return t;
    }

    private GradientDrawable rounded(int color, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    private Button bigButton(String label, final Runnable action) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextColor(TEXT);
        b.setTextSize(17);
        b.setBackground(rounded(CARD, 14));
        b.setMinHeight(dp(64));
        b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { action.run(); }
        });
        return b;
    }

    private void addGrid(List<Button> buttons, int cols) {
        GridLayout g = new GridLayout(this);
        g.setColumnCount(cols);
        for (Button b : buttons) {
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = 0;
            lp.height = GridLayout.LayoutParams.WRAP_CONTENT;
            lp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            lp.setMargins(dp(4), dp(4), dp(4), dp(4));
            b.setLayoutParams(lp);
            g.addView(b);
        }
        content.addView(g);
    }

    private void send(final int carrierHz, final int[] pattern, final String what) {
        if (!Ir.hasEmitter(this)) {
            Toast.makeText(this, "この端末には赤外線がありません", Toast.LENGTH_SHORT).show();
            return;
        }
        Vibrator vib = (Vibrator) getSystemService(VIBRATOR_SERVICE);
        if (vib != null) vib.vibrate(30);
        new Thread(new Runnable() {
            @Override public void run() {
                final boolean ok = Ir.transmit(MainActivity.this, carrierHz, pattern);
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        Toast.makeText(MainActivity.this,
                                ok ? what + " を送信しました" : "送信に失敗しました",
                                Toast.LENGTH_SHORT).show();
                    }
                });
            }
        }).start();
    }

    private boolean isFavorite(String kind, String id) {
        return prefs.getBoolean("fav_" + kind + "_" + id, false);
    }

    private void rememberRecent(String kind, String id, String name) {
        String key = "recent_" + kind;
        String cur = prefs.getString(key, "");
        List<String> items = new ArrayList<>();
        items.add(id + "|" + name);
        for (String s : cur.split(";")) {
            if (!s.isEmpty() && !s.startsWith(id + "|") && items.size() < 4) items.add(s);
        }
        StringBuilder sb = new StringBuilder();
        for (String s : items) { if (sb.length() > 0) sb.append(";"); sb.append(s); }
        prefs.edit().putString(key, sb.toString()).apply();
    }

    // ---------- テレビ ----------
    private void buildTv() {
        final List<Codes.TvMaker> makers = Codes.tvMakers();
        String savedId = prefs.getString("tv_maker", makers.get(0).id);
        tvMaker = makers.get(0);
        for (Codes.TvMaker m : makers) if (m.id.equals(savedId)) tvMaker = m;

        content.addView(label("メーカーを選んでください（★はお気に入り）", 14, SUB));
        List<Button> makerBtns = new ArrayList<>();
        for (final Codes.TvMaker m : makers) {
            String star = isFavorite("tv", m.id) ? "★ " : "";
            final boolean selected = m.id.equals(tvMaker.id);
            Button b = bigButton(star + m.name, new Runnable() {
                @Override public void run() {
                    prefs.edit().putString("tv_maker", m.id).apply();
                    rememberRecent("tv", m.id, m.name);
                    buildTvRefresh();
                }
            });
            if (selected) b.setBackground(rounded(ACCENT, 14));
            makerBtns.add(b);
        }
        addGrid(makerBtns, 2);

        String recent = prefs.getString("recent_tv", "");
        if (!recent.isEmpty()) {
            StringBuilder sb = new StringBuilder("最近使った: ");
            for (String s : recent.split(";")) {
                String[] parts = s.split("\\|");
                if (parts.length == 2) sb.append(parts[1]).append("　");
            }
            content.addView(label(sb.toString(), 12, SUB));
        }

        final Codes.TvMaker maker = tvMaker;
        Button fav = bigButton(isFavorite("tv", maker.id) ? "★ お気に入り解除" : "☆ お気に入りに追加",
                new Runnable() {
                    @Override public void run() {
                        prefs.edit().putBoolean("fav_tv_" + maker.id,
                                !isFavorite("tv", maker.id)).apply();
                        buildTvRefresh();
                    }
                });
        fav.setTextSize(14);
        content.addView(fav);

        content.addView(label(maker.name + "：" + maker.note, 13, SUB));
        content.addView(label("効かない場合は、メーカーの別系統やカスタム送信を試してください。", 12, SUB));

        List<Button> btns = new ArrayList<>();
        for (final java.util.Map.Entry<String, Long> e : maker.buttons.entrySet()) {
            final String name = e.getKey();
            final long code = e.getValue();
            Button b = bigButton(name, new Runnable() {
                @Override public void run() {
                    rememberRecent("tv", maker.id, maker.name);
                    send(maker.carrierHz, Codes.tvPattern(maker, code),
                            maker.name + "「" + name + "」");
                }
            });
            if ("電源".equals(name)) b.setBackground(rounded(0xFF8A2D2D, 14));
            btns.add(b);
        }
        addGrid(btns, 3);
        content.addView(label("※ 東芝テレビは確度の高いコードを確認できていないため未対応です。", 12, SUB));
    }

    private void buildTvRefresh() {
        content.removeAllViews();
        buildTv();
    }

    // ---------- エアコン ----------
    private void buildAc() {
        final List<Ac.Maker> makers = Ac.makers();
        String savedId = prefs.getString("ac_maker", "daikin");
        acMaker = makers.get(0);
        for (Ac.Maker m : makers) if (m.id.equals(savedId)) acMaker = m;

        content.addView(label("メーカーを選んでください", 14, SUB));
        List<Button> makerBtns = new ArrayList<>();
        for (final Ac.Maker m : makers) {
            final boolean selected = m.id.equals(acMaker.id);
            Button b = bigButton(m.name + (m.supported ? "" : "（未対応）"), new Runnable() {
                @Override public void run() {
                    prefs.edit().putString("ac_maker", m.id).apply();
                    rememberRecent("ac", m.id, m.name);
                    content.removeAllViews();
                    buildAc();
                }
            });
            b.setTextSize(15);
            if (selected) b.setBackground(rounded(ACCENT, 14));
            makerBtns.add(b);
        }
        addGrid(makerBtns, 2);

        final Ac.Maker maker = acMaker;
        content.addView(label(maker.name + "：" + maker.note, 13, SUB));
        if (!maker.supported) {
            content.addView(label("このメーカーは現在未対応です。対応メーカーを選んでください。", 14, 0xFFFF6B6B));
            return;
        }

        content.addView(label("運転モード", 14, SUB));
        List<Button> modeBtns = new ArrayList<>();
        for (int i = 0; i < Ac.MODE_NAMES.length; i++) {
            final int mode = i;
            Button b = bigButton(Ac.MODE_NAMES[i], new Runnable() {
                @Override public void run() {
                    acMode = mode;
                    prefs.edit().putInt("ac_mode", mode).apply();
                    content.removeAllViews(); buildAc();
                }
            });
            b.setTextSize(15);
            if (mode == acMode) b.setBackground(rounded(ACCENT, 14));
            modeBtns.add(b);
        }
        addGrid(modeBtns, 3);

        final TextView tempLabel = label("設定温度：" + acTemp + "℃", 20, TEXT);
        tempLabel.setGravity(Gravity.CENTER);
        content.addView(tempLabel);
        List<Button> tempBtns = new ArrayList<>();
        tempBtns.add(bigButton("温度 －", new Runnable() {
            @Override public void run() {
                acTemp = Math.max(16, acTemp - 1);
                prefs.edit().putInt("ac_temp", acTemp).apply();
                tempLabel.setText("設定温度：" + acTemp + "℃");
            }
        }));
        tempBtns.add(bigButton("温度 ＋", new Runnable() {
            @Override public void run() {
                acTemp = Math.min(30, acTemp + 1);
                prefs.edit().putInt("ac_temp", acTemp).apply();
                tempLabel.setText("設定温度：" + acTemp + "℃");
            }
        }));
        addGrid(tempBtns, 2);

        content.addView(label("風量", 14, SUB));
        List<Button> fanBtns = new ArrayList<>();
        for (int i = 0; i < Ac.FAN_NAMES.length; i++) {
            final int fan = i;
            Button b = bigButton(Ac.FAN_NAMES[i], new Runnable() {
                @Override public void run() {
                    acFan = fan;
                    prefs.edit().putInt("ac_fan", fan).apply();
                    content.removeAllViews(); buildAc();
                }
            });
            b.setTextSize(15);
            if (fan == acFan) b.setBackground(rounded(ACCENT, 14));
            fanBtns.add(b);
        }
        addGrid(fanBtns, 4);

        content.addView(label("エアコンは状態一式をまとめて送ります。設定を変えたら「送信」を押してください。", 12, SUB));
        List<Button> sendBtns = new ArrayList<>();
        Button on = bigButton("運転開始（送信）", new Runnable() {
            @Override public void run() {
                acPower = true;
                rememberRecent("ac", maker.id, maker.name);
                send("panasonic_ac".equals(maker.id) ? 37000 : 38000, Ac.pattern(maker.id, true, acMode, acTemp, acFan),
                        maker.name + " " + Ac.MODE_NAMES[acMode] + " " + acTemp + "℃");
            }
        });
        on.setBackground(rounded(0xFF2D7A3A, 14));
        sendBtns.add(on);
        Button off = bigButton("停止（送信）", new Runnable() {
            @Override public void run() {
                acPower = false;
                send("panasonic_ac".equals(maker.id) ? 37000 : 38000, Ac.pattern(maker.id, false, acMode, acTemp, acFan),
                        maker.name + " 停止");
            }
        });
        off.setBackground(rounded(0xFF8A2D2D, 14));
        sendBtns.add(off);
        addGrid(sendBtns, 2);
    }

    // ---------- カスタム ----------
    private void buildCustom() {
        content.addView(label("上級者向け：プロトコル・アドレス・コマンドを直接指定して送信します（16進数）", 13, SUB));
        final Spinner proto = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item,
                new String[]{"NEC", "Samsung32", "Sony SIRC", "家製協（パナソニックTV形式）", "シャープ（実験的）"});
        proto.setAdapter(adapter);
        content.addView(label("プロトコル", 14, SUB));
        content.addView(proto);

        final EditText addr = new EditText(this);
        addr.setHint("アドレス（例: 20）");
        addr.setTextColor(TEXT);
        addr.setHintTextColor(SUB);
        addr.setInputType(InputType.TYPE_CLASS_TEXT);
        content.addView(label("アドレス（16進）", 14, SUB));
        content.addView(addr);

        final EditText cmd = new EditText(this);
        cmd.setHint("コマンド（例: 10、家製協は 0100BCBD のような32bit）");
        cmd.setTextColor(TEXT);
        cmd.setHintTextColor(SUB);
        content.addView(label("コマンド（16進）", 14, SUB));
        content.addView(cmd);

        Button sendBtn = bigButton("送信", new Runnable() {
            @Override public void run() {
                try {
                    long a = Long.parseLong(addr.getText().toString().trim(), 16);
                    long c = Long.parseLong(cmd.getText().toString().trim(), 16);
                    int carrier;
                    int[] pattern;
                    switch (proto.getSelectedItemPosition()) {
                        case 1: carrier = 38000; pattern = Ir.samsung((int) a, (int) c); break;
                        case 2: carrier = 40000; pattern = Ir.sirc((int) c, (int) a); break;
                        case 3: carrier = 37000; pattern = Ir.panasonicTv((int) a, c); break;
                        case 4: carrier = 38000; pattern = Ir.sharpTv((int) a, (int) c); break;
                        default: carrier = 38000; pattern = Ir.nec((int) a, (int) c); break;
                    }
                    send(carrier, pattern, "カスタムコード");
                } catch (NumberFormatException e) {
                    Toast.makeText(MainActivity.this, "16進数で入力してください", Toast.LENGTH_SHORT).show();
                }
            }
        });
        sendBtn.setBackground(rounded(ACCENT, 14));
        content.addView(sendBtn);
        content.addView(label("例）LGテレビ電源: NEC / アドレス 20 / コマンド 10\n"
                + "例）ソニー電源: Sony SIRC / アドレス 1 / コマンド 15\n"
                + "例）パナソニック電源: 家製協 / アドレス 4004 / コマンド 0100BCBD", 12, SUB));
    }

    // ---------- ヘルプ ----------
    private void buildHelp() {
        String text =
                "■ このアプリについて\n"
                + "スマホの赤外線（IRブラスター）を使って、テレビやエアコンを操作するリモコンアプリです。\n\n"
                + "■ 使える端末\n"
                + "赤外線送信機能のあるAndroid端末だけです（Xiaomiの一部機種など）。"
                + "赤外線のない端末では使えません。画面上部に搭載状況を表示します。\n\n"
                + "■ 使い方\n"
                + "1. スマホの上部（赤外線が出る部分）を機器の受光部に向ける\n"
                + "2. メーカーを選んでボタンを押す\n"
                + "エアコンはモード・温度・風量を選んでから「運転開始（送信）」を押してください。\n\n"
                + "■ 効かない場合\n"
                + "コードは公開資料に基づいていますが、機種・世代・リモコン系列によって効かない場合があります。"
                + "LGはA/B両系統を用意しています。シャープ・日立テレビと三菱電機エアコンは実験的対応です。\n\n"
                + "■ 学習機能について\n"
                + "ほとんどのスマホには赤外線の受信機能がないため、純正リモコンの信号を学習する機能はありません。\n\n"
                + "■ 対応状況\n"
                + "テレビ：ソニー、パナソニック、LG（2系統）、サムスン、シャープ（実験的）、日立（実験的・一部）\n"
                + "エアコン：ダイキン、パナソニック、三菱電機（実験的）。"
                + "日立・シャープ・東芝・富士通ゼネラルのエアコンは未対応です。\n\n"
                + "作者：ジャーヴィス（主: @takas1kari2013）";
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(TEXT);
        t.setTextSize(14);
        t.setLineSpacing(0, 1.3f);
        content.addView(t);
    }
}
