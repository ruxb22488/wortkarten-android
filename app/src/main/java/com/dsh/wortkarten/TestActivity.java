package com.dsh.wortkarten;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Random;

/**
 * 三层测试（和网页版同款）：整屏固定布局，选项按权重平分剩余高度 —— 任何屏幕都不用滚动找答案。
 *
 *  mode=word   单词：第一次 选词义 → 第二次 看语境 → 第三次 裸回忆
 *  mode=listen 听力：听单词选义 → 听例句选义 → 听音选拼写
 *  mode=reading 阅读：三轮，每轮一段德语对话 + 理解题
 */
public class TestActivity extends Activity {
    static final int C_PAPER = 0xFFFBF5E6, C_INK = 0xFF2B2418, C_MUTED = 0xFF8A7F6A,
            C_CARD = 0xFFFFFDF6, C_GREEN = 0xFF5E8C4A, C_RED = 0xFFB5544A, C_LINE = 0xFFE2D6BD,
            C_GOLD = 0xFF8A6A2F;

    String mode = "word";
    Speaker spk;
    LinearLayout page;
    Random rnd = new Random();

    // 单词 / 听力
    int[] ids = new int[0];
    int round = 1, pos = 0, score = 0, asked = 0;
    boolean[] ok = new boolean[0];
    String[] opts = null;
    int correct = -1, sel = -1;
    boolean revealed = false;
    boolean fresh = true;

    // 阅读
    JSONArray texts = null;
    int rRound = 0, rQi = 0, rSel = -1, rScore = 0, rAsked = 0;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Data.load(this);
        spk = new Speaker(this);
        String m = getIntent().getStringExtra("mode");
        if (m != null && m.length() > 0) mode = m;

        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(C_PAPER);
        page.setPadding(dp(14), dp(10), dp(14), dp(12));
        setContentView(page);

        if ("reading".equals(mode)) startReading(); else startWords();
    }

    @Override
    protected void onPause() { if (spk != null) spk.stop(); super.onPause(); }

    @Override
    protected void onDestroy() { if (spk != null) spk.release(); super.onDestroy(); }

    // ---------------- 小工具 ----------------
    int dp(float v) { return (int) (v * getResources().getDisplayMetrics().density + 0.5f); }

    TextView tv(String s, float sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setLineSpacing(dp(2), 1f);
        return t;
    }

    LinearLayout row() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    LinearLayout.LayoutParams lp(int w, int h, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.topMargin = top;
        return p;
    }

    GradientDrawable rounded(int fill, float radiusDp, int stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(radiusDp));
        g.setColor(fill);
        if (stroke != 0) g.setStroke(dp(1), stroke);
        return g;
    }

    Button smallBtn(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextSize(14);
        b.setTextColor(C_INK);
        b.setAllCaps(false);
        b.setBackground(rounded(C_CARD, 12, C_LINE));
        b.setPadding(dp(8), dp(4), dp(8), dp(4));
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setMinimumWidth(0);
        b.setSingleLine(false);
        return b;
    }

    Button optionBtn(String text) {
        Button b = smallBtn(text);
        b.setTextSize(16);
        b.setMaxLines(4);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(8), dp(2), dp(8), dp(2));
        return b;
    }

    Button primaryBtn(String text) {
        Button b = smallBtn(text);
        b.setTextSize(16);
        b.setTextColor(0xFFFFFFFF);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setBackground(rounded(C_GREEN, 12, 0));
        b.setPadding(dp(14), dp(8), dp(14), dp(8));
        return b;
    }

    // ---------------- 单词 / 听力 ----------------
    void startWords() {
        String unitId = getIntent().getStringExtra("unit");
        int[] d = (unitId != null && unitId.length() > 0) ? Data.unitWords(unitId) : Data.dailyIds(this);
        if (d.length > 24) {
            int[] cut = new int[24];
            System.arraycopy(d, 0, cut, 0, 24);
            d = cut;
        }
        ArrayList<Integer> l = new ArrayList<Integer>();
        for (int i = 0; i < d.length; i++) l.add(d[i]);
        Collections.shuffle(l);
        ids = new int[l.size()];
        for (int i = 0; i < ids.length; i++) ids[i] = l.get(i);
        ok = new boolean[ids.length];
        for (int i = 0; i < ok.length; i++) ok[i] = true;
        round = 1; pos = 0; score = 0; asked = 0; sel = -1; opts = null; revealed = false; fresh = true;
        render();
    }

    String roundName() {
        if ("listen".equals(mode)) {
            return round == 1 ? "第 1 轮 · 听单词选意思" : round == 2 ? "第 2 轮 · 听例句选意思" : "第 3 轮 · 听单词选拼写";
        }
        return round == 1 ? "第 1 轮 · 选词义" : round == 2 ? "第 2 轮 · 看语境" : "第 3 轮 · 裸回忆";
    }

    String[] pool(int kind) {
        // kind 0 = 中文释义, 1 = 例句中文, 2 = 德语词条
        int n = Data.count();
        ArrayList<String> out = new ArrayList<String>();
        for (int i = 0; i < n; i++) {
            String s = kind == 0 ? Data.zh(i) : kind == 1 ? Data.exZh(i) : Data.term(i);
            if (s != null && s.length() > 0) out.add(s);
        }
        return out.toArray(new String[0]);
    }

    void makeOptions(String correctText, String[] p) {
        ArrayList<String> out = new ArrayList<String>();
        HashSet<String> seen = new HashSet<String>();
        out.add(correctText);
        seen.add(correctText);
        int guard = 0;
        while (out.size() < 4 && guard++ < 900 && p.length > 0) {
            String t = p[rnd.nextInt(p.length)];
            if (t == null || t.length() == 0 || seen.contains(t)) continue;
            seen.add(t);
            out.add(t);
        }
        Collections.shuffle(out, rnd);
        opts = out.toArray(new String[0]);
        correct = out.indexOf(correctText);
        sel = -1;
    }

    void speakCurrent() {
        if (ids.length == 0) return;
        int i = ids[pos];
        if (round == 2) spk.speakExample(i); else spk.speakWord(i);
    }

    void render() {
        page.removeAllViews();
        if ("reading".equals(mode)) { renderReading(); return; }
        renderWords();
    }

    void renderWords() {
        if (ids.length == 0) {
            page.addView(tv("今天还没有词，先去「今日」看看。", 16, C_MUTED, false));
            return;
        }
        if (pos >= ids.length) {
            if (round < 3) { round++; pos = 0; sel = -1; opts = null; revealed = false; fresh = true; }
            else { doneScreen(); return; }
        }
        final int i = ids[pos];
        boolean listen = "listen".equals(mode);

        LinearLayout head = row();
        Button quit = smallBtn("← 退出");
        quit.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        head.addView(quit);
        TextView ttl = tv("listen".equals(mode) ? "听力测试" : "三层测试", 16, C_INK, true);
        ttl.setGravity(Gravity.CENTER);
        ttl.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(ttl);
        head.addView(tv(score + " / " + asked, 14, C_MUTED, false));
        page.addView(head);

        page.addView(tv(roundName() + " · " + (pos + 1) + " / " + ids.length, 12, C_MUTED, false), lp(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, dp(6)));

        ProgressBar pb = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        pb.setMax(ids.length * 3);
        pb.setProgress((round - 1) * ids.length + pos);
        page.addView(pb, lp(LinearLayout.LayoutParams.MATCH_PARENT, dp(10), dp(4)));

        // ---- 题干区（吃掉剩余高度） ----
        LinearLayout q = new LinearLayout(this);
        q.setOrientation(LinearLayout.VERTICAL);
        q.setGravity(Gravity.CENTER);
        page.addView(q, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        boolean choiceRound = round == 1 || listen;
        if (choiceRound) {
            if (listen) {
                Button play = primaryBtn("🔊 再听一遍");
                play.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { speakCurrent(); }
                });
                q.addView(play);
                q.addView(tv(round == 3 ? "听单词，选出它的拼写" : "听录音，选出它的意思", 13, C_MUTED, false), lp(LinearLayout.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, dp(10)));
                speakCurrent();
            } else {
                TextView w = tv(Data.term(i), 34, C_INK, true);
                w.setGravity(Gravity.CENTER);
                q.addView(w);
                String forms = Data.forms(i);
                if (forms.length() > 0) q.addView(tv(forms, 15, C_MUTED, false), lp(LinearLayout.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, dp(4)));
            }
        } else if (round == 2) {
            String ex = Data.ex(i);
            if (ex == null || ex.length() == 0) ex = Data.term(i);
            TextView w = tv(ex, 22, C_INK, true);
            w.setGravity(Gravity.CENTER);
            q.addView(tv("看语境，回忆这个词的意思", 12, C_MUTED, false));
            q.addView(w, lp(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, dp(10)));
        } else {
            TextView w = tv(Data.term(i), 34, C_INK, true);
            w.setGravity(Gravity.CENTER);
            q.addView(tv("裸回忆：这个词什么意思？", 12, C_MUTED, false));
            q.addView(w, lp(LinearLayout.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, dp(8)));
        }

        // ---- 选项 / 答案区 ----
        if (choiceRound) {
            if (opts == null) {
                if (listen) {
                    if (round == 1) makeOptions(Data.zh(i), pool(0));
                    else if (round == 2) {
                        String z = Data.exZh(i);
                        if (z == null || z.length() == 0) z = Data.zh(i);
                        makeOptions(z, pool(1));
                    } else makeOptions(Data.term(i), pool(2));
                } else {
                    makeOptions(Data.zh(i), pool(0));
                }
            }
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            for (int k = 0; k < opts.length; k++) {
                final int kk = k;
                Button b = optionBtn(opts[k]);
                if (sel >= 0) {
                    if (k == correct) b.setBackground(rounded(0xFFEAF4EC, 12, C_GREEN));
                    else if (k == sel) b.setBackground(rounded(0xFFF9E9E6, 12, C_RED));
                    b.setEnabled(false);
                    b.setAlpha(k == correct || k == sel ? 1f : 0.55f);
                }
                b.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        if (sel >= 0) return;
                        sel = kk;
                        asked++;
                        boolean good = (kk == correct);
                        if (good) score++;
                        if (!good) ok[pos] = false;
                        render();
                    }
                });
                LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
                bp.topMargin = dp(6);
                box.addView(b, bp);
            }
            page.addView(box, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1.6f));

            // 固定高度的反馈区：无论有没有“下一题/熟悉度”，布局都不跳
            FrameLayout footBox = new FrameLayout(this);
            page.addView(footBox, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(78), dp(6)));
            if (sel >= 0) {
                boolean good = sel == correct;
                if (good) {
                    LinearLayout fr = new LinearLayout(this);
                    fr.setOrientation(LinearLayout.VERTICAL);
                    TextView fl = tv("答对了！这个词你有多熟悉？", 12, C_MUTED, false);
                    fl.setGravity(Gravity.CENTER);
                    fr.addView(fl);
                    LinearLayout btns = row();
                    String[] fnames = {"未知", "模糊", "已知"};
                    int[] ffills = {0xFFFBEEEB, 0xFFFDF3DD, 0xFFEAF4EC};
                    int[] fcols = {C_RED, 0xFF9A7A2F, C_GREEN};
                    for (int k = 0; k < 3; k++) {
                        final int lv = k;
                        Button fb = smallBtn(fnames[k]);
                        fb.setTextSize(14);
                        fb.setTextColor(fcols[k]);
                        fb.setTypeface(Typeface.DEFAULT_BOLD);
                        fb.setBackground(rounded(ffills[k], 10, 0));
                        fb.setOnClickListener(new View.OnClickListener() {
                            @Override public void onClick(View v) { rateFam(lv); }
                        });
                        LinearLayout.LayoutParams bp2 = new LinearLayout.LayoutParams(0, dp(42), 1f);
                        if (k > 0) bp2.leftMargin = dp(6);
                        btns.addView(fb, bp2);
                    }
                    fr.addView(btns, lp(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, dp(4)));
                    footBox.addView(fr);
                } else {
                    LinearLayout fr = row();
                    fr.addView(tv("✗ 正确答案：" + opts[correct], 14, C_RED, true),
                            new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                    Button nx = primaryBtn("下一题 →");
                    nx.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) { nextWord(); }
                    });
                    fr.addView(nx);
                    footBox.addView(fr, new FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER_VERTICAL));
                }
            }
        } else {
            // 第 2 / 3 轮：看答案 → 自评
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setGravity(Gravity.CENTER);
            page.addView(box, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1.2f));
            if (!revealed) {
                Button rv = primaryBtn("看答案");
                rv.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { revealed = true; render(); }
                });
                box.addView(rv);
            } else {
                box.addView(tv(Data.zh(i), 20, C_INK, true));
                String ex = Data.ex(i);
                if (ex != null && ex.length() > 0) {
                    box.addView(tv(ex, 14, C_MUTED, false), lp(LinearLayout.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, dp(6)));
                }
                box.addView(tv(Data.term(i) + (Data.forms(i).length() > 0 ? " · " + Data.forms(i) : ""), 14, C_GOLD, false), lp(LinearLayout.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, dp(6)));

                LinearLayout btns = row();
                Button no = smallBtn("没记住");
                no.setTextSize(16);
                no.setBackground(rounded(0xFFF9E9E6, 12, C_RED));
                no.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { rate(false); }
                });
                Button yes = smallBtn("记得");
                yes.setTextSize(16);
                yes.setBackground(rounded(0xFFEAF4EC, 12, C_GREEN));
                yes.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { rate(true); }
                });
                btns.addView(no, new LinearLayout.LayoutParams(0, dp(50), 1f));
                LinearLayout.LayoutParams g = new LinearLayout.LayoutParams(dp(10), dp(50));
                btns.addView(new View(this), g);
                btns.addView(yes, new LinearLayout.LayoutParams(0, dp(50), 1f));
                box.addView(btns, lp(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, dp(12)));
            }
        }
        if (fresh) {
            fresh = false;
            for (int k = 0; k < page.getChildCount(); k++) animIn(page.getChildAt(k), 32 * k);
        } else if (sel >= 0 || revealed) {
            if (page.getChildCount() > 0) pop(page.getChildAt(page.getChildCount() - 1));
        }
    }

    void animIn(View v, int delayMs) {
        v.setAlpha(0f);
        v.setTranslationY(dp(10));
        v.animate().alpha(1f).translationY(0f).setStartDelay(delayMs).setDuration(220)
                .setInterpolator(new DecelerateInterpolator()).start();
    }

    void pop(View v) {
        v.setScaleX(0.92f); v.setScaleY(0.92f);
        v.animate().scaleX(1f).scaleY(1f).setDuration(240).setInterpolator(new OvershootInterpolator(2f)).start();
    }

    void rateFam(int lv) {
        if (ids.length == 0) return;
        Data.rate(this, ids[pos], lv);
        nextWord();
    }

    void rate(boolean known) {
        asked++;
        if (known) score++; else ok[pos] = false;
        if ("word".equals(mode) && round == 3) Data.mark(this, ids[pos], ok[pos]);
        nextWord();
    }

    void nextWord() {
        sel = -1;
        opts = null;
        revealed = false;
        fresh = true;
        pos++;
        render();
    }

    // ---------------- 阅读：德福风格长文（全德语题干） ----------------
    void startReading() {
        JSONArray all = Data.lesen;
        ArrayList<Integer> idx = new ArrayList<Integer>();
        for (int i = 0; i < all.length(); i++) idx.add(i);
        Collections.shuffle(idx);
        texts = new JSONArray();
        for (int k = 0; k < Math.min(3, idx.size()); k++) {
            try { texts.put(all.get(idx.get(k))); } catch (Exception e) { }
        }
        rRound = 0; rQi = 0; rSel = -1; rScore = 0; rAsked = 0; fresh = true;
        render();
    }

    void renderReading() {
        if (texts == null || texts.length() == 0) {
            page.addView(tv("没有阅读材料。", 16, C_MUTED, false));
            return;
        }
        if (rRound >= texts.length()) { doneScreen(); return; }
        final JSONObject t = texts.optJSONObject(rRound);
        JSONArray qs = t.optJSONArray("q");
        if (qs == null) qs = new JSONArray();
        if (rQi >= qs.length()) { rRound++; rQi = 0; rSel = -1; render(); return; }

        LinearLayout head = row();
        Button quit = smallBtn("← 退出");
        quit.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        head.addView(quit);
        TextView ttl = tv("Leseverstehen", 16, C_INK, true);
        ttl.setGravity(Gravity.CENTER);
        ttl.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(ttl);
        head.addView(tv(rScore + " / " + rAsked, 14, C_MUTED, false));
        page.addView(head);

        page.addView(tv("Text " + (rRound + 1) + " / " + texts.length() + " · Aufgabe " + (rQi + 1) + " / " + qs.length(),
                12, C_MUTED, false), lp(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, dp(6)));

        // 长文：占剩余高度，内部可滚动
        ScrollView sv = new ScrollView(this);
        LinearLayout art = new LinearLayout(this);
        art.setOrientation(LinearLayout.VERTICAL);
        art.setPadding(dp(12), dp(10), dp(12), dp(12));
        art.setBackground(rounded(C_CARD, 14, C_LINE));
        art.addView(tv(t.optString("t", ""), 19, C_INK, true));
        art.addView(tv(t.optString("lvl", "") + " · " + t.optString("topic", "") + " · " + t.optInt("w", 0) + " Wörter",
                11, C_MUTED, false), lp(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, dp(2)));
        JSONArray ps = t.optJSONArray("paras");
        int np = ps == null ? 0 : ps.length();
        for (int k = 0; k < np; k++) {
            TextView pv = tv(ps.optString(k, ""), 15, C_INK, false);
            pv.setLineSpacing(dp(4), 1.12f);
            art.addView(pv, lp(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, dp(10)));
        }
        sv.addView(art);
        page.addView(sv, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        // 题目 + 4 个选项：固定在下方，不用滚动找答案
        JSONObject q = qs.optJSONObject(rQi);
        String stem = q == null ? "" : q.optString("q", "");
        page.addView(tv(stem, 15, C_INK, true), lp(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, dp(10)));

        JSONArray o = q == null ? null : q.optJSONArray("o");
        int ans = q == null ? 0 : q.optInt("a", 0);
        int cnt = o == null ? 0 : o.length();
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        for (int k = 0; k < cnt; k++) {
            final int kk = k;
            Button b = optionBtn(o.optString(k, ""));
            if (rSel >= 0) {
                if (k == ans) b.setBackground(rounded(0xFFEAF4EC, 12, C_GREEN));
                else if (k == rSel) b.setBackground(rounded(0xFFF9E9E6, 12, C_RED));
                b.setEnabled(false);
                b.setAlpha(k == ans || k == rSel ? 1f : 0.55f);
            }
            b.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (rSel >= 0) return;
                    rSel = kk;
                    rAsked++;
                    if (kk == ans) rScore++;
                    render();
                }
            });
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
            bp.topMargin = dp(6);
            box.addView(b, bp);
        }
        page.addView(box, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1.1f));

        if (rSel >= 0) {
            boolean good = rSel == ans;
            page.addView(tv(good ? "✓ Richtig" : "✗ Richtig ist " + "ABCD".substring(Math.min(3, Math.max(0, ans)), Math.min(4, Math.max(1, ans + 1))),
                    14, good ? C_GREEN : C_RED, true), lp(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, dp(6)));
            String why = q == null ? "" : q.optString("why", "");
            if (why.length() > 0) page.addView(tv(why, 12, C_MUTED, false), lp(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, dp(2)));
            Button nx = primaryBtn("Weiter →");
            nx.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { rQi++; rSel = -1; fresh = true; render(); }
            });
            page.addView(nx, lp(LinearLayout.LayoutParams.MATCH_PARENT, dp(44), dp(6)));
        }
        if (fresh) {
            fresh = false;
            for (int k = 0; k < page.getChildCount(); k++) animIn(page.getChildAt(k), 32 * k);
        } else if (rSel >= 0) {
            if (page.getChildCount() > 0) pop(page.getChildAt(page.getChildCount() - 1));
        }
    }

    // ---------------- 结束 ----------------
    void doneScreen() {
        page.removeAllViews();
        String name = "reading".equals(mode) ? "阅读理解完成" : "listen".equals(mode) ? "听力测试完成" : "三层测试完成";
        TextView t = tv(name, 24, C_INK, true);
        t.setGravity(Gravity.CENTER);
        page.addView(t, lp(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, dp(30)));
        int sc = "reading".equals(mode) ? rScore : score;
        int as = "reading".equals(mode) ? rAsked : asked;
        TextView s = tv(sc + " / " + as, 40, C_GREEN, true);
        s.setGravity(Gravity.CENTER);
        page.addView(s, lp(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, dp(10)));
        TextView p = tv("正确率 " + (as == 0 ? 0 : Math.round(sc * 100f / as)) + "%", 14, C_MUTED, false);
        p.setGravity(Gravity.CENTER);
        page.addView(p, lp(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, dp(4)));

        Button again = primaryBtn("再来一次");
        again.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if ("reading".equals(mode)) startReading(); else startWords();
            }
        });
        page.addView(again, lp(LinearLayout.LayoutParams.MATCH_PARENT, dp(52), dp(24)));
        Button back = smallBtn("返回");
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        page.addView(back, lp(LinearLayout.LayoutParams.MATCH_PARENT, dp(48), dp(10)));
    }
}
