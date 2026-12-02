package ru.playsoftware.j2meloader.home;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import ru.playsoftware.j2meloader.util.Fonts;

/** A small arcade on every phone: Blob Dash, Snek and Pop 2048, with levels, a daily challenge and badges. */
final class ArcadeApp extends MiniApps.App {
	static final int BG = 0xFF1A1030, BG2 = 0xFF2B1A55, PINK = 0xFFFF5FB0, LAV = 0xFFB9A2FF, CYAN = 0xFF5EEAF2,
			YEL = 0xFFFFE066, INK = 0xFFFFFFFF, DIM = 0xFFB7A9DA;

	private final ScrollView sv;
	private final LinearLayout box;
	private GameView game;
	private String page = "menu";

	ArcadeApp(Context c, MiniApps.Host h) {
		super(c, h);
		setBackgroundColor(BG);
		sv = new ScrollView(c);
		box = new LinearLayout(c);
		box.setOrientation(LinearLayout.VERTICAL);
		box.setPadding(Fonts.f(14), Fonts.f(10), Fonts.f(14), Fonts.f(14));
		sv.addView(box, new LayoutParams(-1, -2));
		addView(sv, new LayoutParams(-1, -1));
		for (String m : Progress.update(c)) host.toast(m);
		menu();
	}

	// ------------------------------------------------------------ helpers
	private TextView label(String t, float size, int color, boolean bold) {
		TextView v = tv(t, size, bold);
		v.setTextColor(color);
		return v;
	}

	/** Title with a pink and a cyan ghost, like a glitching stream overlay. */
	private View glitchTitle(String text) {
		final String t = text;
		View v = new View(getContext()) {
			@Override
			protected void onDraw(Canvas cv) {
				Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
				p.setTypeface(Fonts.bold(getContext()));
				p.setTextSize(Fonts.f(30));
				float y = getHeight() * 0.75f, d = Fonts.f(2);
				p.setColor(CYAN);
				cv.drawText(t, d, y, p);
				p.setColor(PINK);
				cv.drawText(t, -d + Fonts.f(2), y, p);
				p.setColor(INK);
				cv.drawText(t, Fonts.f(2), y, p);
			}
		};
		v.setLayoutParams(new LinearLayout.LayoutParams(-1, Fonts.f(44)));
		return v;
	}

	private View card(int fill) {
		LinearLayout l = new LinearLayout(getContext());
		l.setOrientation(LinearLayout.VERTICAL);
		android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
		g.setColor(fill);
		g.setCornerRadius(Fonts.f(14));
		l.setBackground(g);
		l.setPadding(Fonts.f(12), Fonts.f(10), Fonts.f(12), Fonts.f(10));
		LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
		lp.topMargin = Fonts.f(8);
		l.setLayoutParams(lp);
		return l;
	}

	private View levelBar(long xp) {
		final float frac = Progress.levelFraction(xp);
		View v = new View(getContext()) {
			@Override
			protected void onDraw(Canvas cv) {
				Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
				RectF r = new RectF(0, 0, getWidth(), getHeight());
				p.setColor(0x44FFFFFF);
				cv.drawRoundRect(r, getHeight() / 2f, getHeight() / 2f, p);
				p.setShader(new LinearGradient(0, 0, getWidth(), 0, PINK, YEL, Shader.TileMode.CLAMP));
				cv.drawRoundRect(new RectF(0, 0, Math.max(getHeight(), getWidth() * frac), getHeight()),
						getHeight() / 2f, getHeight() / 2f, p);
			}
		};
		LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Fonts.f(10));
		lp.topMargin = Fonts.f(4);
		v.setLayoutParams(lp);
		return v;
	}

	private TextView pill(String t, final Runnable r) {
		TextView v = label(t, 1f, 0xFF2B1A55, true);
		v.setGravity(android.view.Gravity.CENTER);
		android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
		g.setColor(PINK);
		g.setCornerRadius(Fonts.f(20));
		v.setBackground(g);
		v.setMinHeight(Fonts.f(40));
		v.setPadding(Fonts.f(12), Fonts.f(6), Fonts.f(12), Fonts.f(6));
		v.setOnClickListener(x -> r.run());
		LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
		lp.topMargin = Fonts.f(8);
		v.setLayoutParams(lp);
		return v;
	}

	// ------------------------------------------------------------ pages
	private void menu() {
		page = "menu";
		game = null;
		box.removeAllViews();
		sv.setVisibility(VISIBLE);
		Context c = getContext();
		box.addView(glitchTitle("ARCADE"));
		long xp = Progress.xp(c);
		int lv = Progress.level(xp);
		View head = card(BG2);
		((LinearLayout) head).addView(label("♥ Level " + lv + "   " + xp + " XP", 1f, YEL, true));
		((LinearLayout) head).addView(levelBar(xp));
		TextView next = label((Progress.xpFor(lv + 1) - xp) + " XP to level " + (lv + 1)
				+ "   ·   " + Progress.unlockedCount(c) + " of " + Progress.ACHS.length + " badges", 0.7f, DIM, false);
		((LinearLayout) head).addView(next);
		box.addView(head);
		View ch = card(BG2);
		boolean done = Progress.challengeDone(c);
		((LinearLayout) ch).addView(label((done ? "✓ " : "★ ") + "Daily challenge", 0.8f, done ? CYAN : PINK, true));
		((LinearLayout) ch).addView(label(Progress.challengeText(c) + (done ? "  (done!)" : "  (+40 XP)"), 0.9f, INK, false));
		box.addView(ch);
		box.addView(pill("🐰 Blob Dash   best " + Progress.best(c, "runner") + " m", () -> start(new RunnerView(c))));
		box.addView(pill("🐍 Snek   best " + Progress.best(c, "snake"), () -> start(new SnakeView(c))));
		box.addView(pill("✨ Pop 2048   best " + Progress.best(c, "t2048"), () -> start(new PopView(c))));
		box.addView(pill("🏅 Badges", this::badges));
		TextView tip = label("Swipe or use the keys: 2 up, 8 down, 4 left, 6 right, 5 jump or OK.", 0.65f, DIM, false);
		tip.setPadding(0, Fonts.f(10), 0, 0);
		box.addView(tip);
	}

	private void badges() {
		page = "badges";
		box.removeAllViews();
		Context c = getContext();
		box.addView(glitchTitle("BADGES"));
		for (Progress.Ach a : Progress.ACHS) {
			boolean got = Progress.unlocked(c, a.id);
			View k = card(BG2);
			((LinearLayout) k).addView(label((got ? "★ " : "☆ ") + a.name, 0.95f, got ? YEL : DIM, true));
			((LinearLayout) k).addView(label(a.desc, 0.75f, got ? INK : DIM, false));
			box.addView(k);
		}
		sv.scrollTo(0, 0);
	}

	private void start(GameView g) {
		page = "game";
		game = g;
		sv.setVisibility(GONE);
		addView(g, new LayoutParams(-1, -1));
		g.begin(new Runnable() {
			@Override
			public void run() {
				close();
			}
		}, msgs -> {
			for (String m : msgs) host.toast(m);
		});
	}

	private void close() {
		if (game != null) {
			game.stopLoop();
			removeView(game);
			game = null;
		}
		menu();
	}

	@Override
	public boolean onBack() {
		if (game != null || !"menu".equals(page)) {
			close();
			return true;
		}
		return false;
	}

	@Override
	public void onMove(int dRow, int dCol) {
		if (game != null) game.key(dCol, dRow);
		else sv.smoothScrollBy(0, dRow * Fonts.f(60));
	}

	@Override
	public void onOk() {
		if (game != null) game.tap();
	}

	@Override
	public void onNumber(int n) {
		if (game == null) return;
		if (n == 2) game.key(0, -1);
		else if (n == 8) game.key(0, 1);
		else if (n == 4) game.key(-1, 0);
		else if (n == 6) game.key(1, 0);
		else if (n == 5) game.tap();
	}

	@Override
	public void onClose() {
		if (game != null) game.stopLoop();
	}

	// ------------------------------------------------------------ games
	abstract static class GameView extends View {
		interface Msgs {
			void say(List<String> m);
		}

		final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
		final Random rnd = new Random();
		final Handler ui = new Handler(Looper.getMainLooper());
		private Runnable exit;
		private Msgs msgs;
		private boolean running;
		private long last;
		private float dx, dy;
		boolean over;
		float t;
		final String id, title;

		GameView(Context c, String id, String title) {
			super(c);
			this.id = id;
			this.title = title;
			p.setTypeface(Fonts.bold(c));
		}

		void begin(Runnable exit, Msgs msgs) {
			this.exit = exit;
			this.msgs = msgs;
			reset();
			running = true;
			last = System.nanoTime();
			postOnAnimation(this::frame);
		}

		void stopLoop() {
			running = false;
		}

		private void frame() {
			if (!running) return;
			long now = System.nanoTime();
			float d = Math.min(0.05f, (now - last) / 1e9f);
			last = now;
			t += d;
			if (getWidth() > 0 && !over) step(d);
			invalidate();
			postOnAnimation(this::frame);
		}

		/** Records the result; shows new badges and the challenge. */
		void finish(int score) {
			over = true;
			Progress.score(getContext(), id, score);
			List<String> news = Progress.update(getContext());
			if (!news.isEmpty() && msgs != null) msgs.say(news);
		}

		abstract void reset();

		abstract void step(float dt);

		abstract void key(int dx, int dy);

		abstract void tap();

		void leave() {
			if (exit != null) exit.run();
		}

		@Override
		public boolean onTouchEvent(MotionEvent e) {
			if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
				dx = e.getX();
				dy = e.getY();
				return true;
			}
			if (e.getActionMasked() == MotionEvent.ACTION_UP) {
				float mx = e.getX() - dx, my = e.getY() - dy, min = Fonts.f(28);
				if (Math.abs(mx) < min && Math.abs(my) < min) {
					if (e.getY() < Fonts.f(34) && e.getX() > getWidth() - Fonts.f(60)) leave();
					else tapAt(e.getX(), e.getY());
				} else if (Math.abs(mx) > Math.abs(my)) {
					key(mx > 0 ? 1 : -1, 0);
				} else {
					key(0, my > 0 ? 1 : -1);
				}
				return true;
			}
			return true;
		}

		void tapAt(float x, float y) {
			tap();
		}

		// shared drawing
		void backdrop(Canvas cv) {
			int w = getWidth(), h = getHeight();
			p.setShader(new LinearGradient(0, 0, 0, h, 0xFF2B1A55, 0xFF140A28, Shader.TileMode.CLAMP));
			cv.drawRect(0, 0, w, h, p);
			p.setShader(null);
			// pixel stars
			p.setColor(0x66FFFFFF);
			for (int i = 0; i < 24; i++) {
				float x = (i * 97 % 100) / 100f * w, y = (i * 53 % 100) / 100f * h * 0.7f;
				float s = Fonts.f(2) + (i % 3);
				if (((int) (t * 2) + i) % 5 != 0) cv.drawRect(x, y, x + s, y + s, p);
			}
		}

		void scan(Canvas cv) {
			p.setColor(0x14000000);
			for (int y = 0; y < getHeight(); y += Fonts.f(4)) cv.drawRect(0, y, getWidth(), y + Fonts.f(1), p);
		}

		void glitchText(Canvas cv, String s, float x, float y, float size, boolean center) {
			p.setTextSize(size);
			p.setTextAlign(center ? Paint.Align.CENTER : Paint.Align.LEFT);
			float d = Fonts.f(2);
			p.setColor(CYAN);
			cv.drawText(s, x + d, y, p);
			p.setColor(PINK);
			cv.drawText(s, x - d, y, p);
			p.setColor(INK);
			cv.drawText(s, x, y, p);
			p.setTextAlign(Paint.Align.LEFT);
		}

		void topBar(Canvas cv, String left) {
			p.setColor(0x88000000);
			cv.drawRect(0, 0, getWidth(), Fonts.f(30), p);
			p.setTextSize(Fonts.f(14));
			p.setColor(YEL);
			cv.drawText(left, Fonts.f(10), Fonts.f(21), p);
			p.setColor(INK);
			p.setTextAlign(Paint.Align.RIGHT);
			cv.drawText("✕ back", getWidth() - Fonts.f(10), Fonts.f(21), p);
			p.setTextAlign(Paint.Align.LEFT);
		}

		void overlay(Canvas cv, String big, String small) {
			p.setColor(0xAA140A28);
			cv.drawRect(0, 0, getWidth(), getHeight(), p);
			glitchText(cv, big, getWidth() / 2f, getHeight() * 0.42f, Fonts.f(30), true);
			p.setColor(INK);
			p.setTextSize(Fonts.f(15));
			p.setTextAlign(Paint.Align.CENTER);
			cv.drawText(small, getWidth() / 2f, getHeight() * 0.42f + Fonts.f(34), p);
			p.setColor(YEL);
			cv.drawText("tap or press 5 to play again", getWidth() / 2f, getHeight() * 0.42f + Fonts.f(60), p);
			p.setTextAlign(Paint.Align.LEFT);
		}
	}

	// ------------------------------------------------------------ Blob Dash
	static final class RunnerView extends GameView {
		private float py, vy, dist, speed, nextObs, nextHeart;
		private int hearts, jumps;
		private float squash;
		private final List<float[]> obs = new ArrayList<>(), pick = new ArrayList<>();
		private int score;
		private boolean record;
		private static final String[] CHAT = {"so cute!!", "go go go", "kyaa~", "don't trip!", "wow", "jump!!", "1000 watching", "nice run"};

		RunnerView(Context c) {
			super(c, "runner", "Blob Dash");
		}

		@Override
		void reset() {
			py = 0;
			vy = 0;
			dist = 0;
			speed = 1f;
			nextObs = 1.2f;
			nextHeart = 0.8f;
			hearts = 0;
			jumps = 0;
			score = 0;
			over = false;
			record = false;
			obs.clear();
			pick.clear();
		}

		private float unit() {
			return getHeight() * 0.09f;
		}

		@Override
		void step(float dt) {
			float u = unit();
			float v = u * 7f * speed; // world speed in px/s
			dist += v * dt;
			speed = 1f + dist / (u * 260f);
			if (speed > 2.4f) speed = 2.4f;
			vy -= u * 38f * dt;
			py += vy * dt;
			if (py <= 0) {
				py = 0;
				vy = 0;
				jumps = 0;
			}
			squash = Math.max(0, squash - dt * 4f);
			nextObs -= dt;
			nextHeart -= dt;
			int w = getWidth();
			if (nextObs <= 0) {
				float hh = u * (0.8f + rnd.nextFloat() * 0.9f);
				obs.add(new float[]{w + u, u * 0.9f, hh});
				nextObs = (1.0f + rnd.nextFloat() * 1.1f) / speed + 0.35f;
			}
			if (nextHeart <= 0) {
				pick.add(new float[]{w + u, u * (1.4f + rnd.nextFloat() * 2.2f)});
				nextHeart = 0.9f + rnd.nextFloat() * 1.4f;
			}
			float px = w * 0.2f, r = u * 0.55f;
			for (int i = obs.size() - 1; i >= 0; i--) {
				float[] o = obs.get(i);
				o[0] -= v * dt;
				if (o[0] < -u * 2) {
					obs.remove(i);
					continue;
				}
				// block box vs the blob's circle (a little forgiving)
				if (px + r * 0.7f > o[0] && px - r * 0.7f < o[0] + o[1] && py < o[2] - r * 0.25f) {
					score = (int) (dist / (u * 0.5f)) + hearts * 5;
					record = Progress.score(getContext(), id, score);
					finish(score);
					return;
				}
			}
			for (int i = pick.size() - 1; i >= 0; i--) {
				float[] k = pick.get(i);
				k[0] -= v * dt;
				if (k[0] < -u) {
					pick.remove(i);
					continue;
				}
				if (Math.abs(k[0] - px) < r + u * 0.3f && Math.abs(k[1] - (py + r)) < r + u * 0.4f) {
					pick.remove(i);
					hearts++;
				}
			}
		}

		@Override
		void key(int dx, int dy) {
			if (dy < 0) tap();
		}

		@Override
		void tap() {
			if (over) {
				reset();
				return;
			}
			if (jumps < 2) {
				vy = unit() * (jumps == 0 ? 15.5f : 13f);
				jumps++;
				squash = 1f;
			}
		}

		@Override
		protected void onDraw(Canvas cv) {
			int w = getWidth(), h = getHeight();
			float u = unit(), ground = h * 0.8f;
			backdrop(cv);
			// far hills
			p.setColor(0x33B9A2FF);
			for (int i = 0; i < 6; i++) {
				float x = ((i * w / 4f) - (dist * 0.15f) % (w * 1.5f)) ;
				if (x < -w) x += w * 1.5f;
				cv.drawCircle(x, ground + u, u * 3f, p);
			}
			// ground
			p.setColor(0xFF2B1A55);
			cv.drawRect(0, ground, w, h, p);
			p.setColor(CYAN);
			cv.drawRect(0, ground, w, ground + Fonts.f(3), p);
			p.setColor(0x44FF5FB0);
			float dash = u * 1.5f, off = (dist % dash);
			for (float x = -off; x < w; x += dash) cv.drawRect(x, ground + u * 0.6f, x + dash * 0.5f, ground + u * 0.7f, p);
			// glitch blocks
			for (float[] o : obs) {
				float l = o[0], r = o[0] + o[1], b = ground, tp = ground - o[2];
				p.setColor(CYAN);
				cv.drawRoundRect(new RectF(l + Fonts.f(2), tp, r + Fonts.f(2), b), Fonts.f(4), Fonts.f(4), p);
				p.setColor(PINK);
				cv.drawRoundRect(new RectF(l - Fonts.f(2), tp, r - Fonts.f(2), b), Fonts.f(4), Fonts.f(4), p);
				p.setColor(0xFF2B1A55);
				cv.drawRoundRect(new RectF(l, tp + Fonts.f(2), r, b), Fonts.f(4), Fonts.f(4), p);
				p.setColor(LAV);
				p.setTextSize(u * 0.6f);
				p.setTextAlign(Paint.Align.CENTER);
				cv.drawText("!", (l + r) / 2f, tp + u * 0.7f, p);
				p.setTextAlign(Paint.Align.LEFT);
			}
			// hearts
			for (float[] k : pick) {
				p.setColor(PINK);
				p.setTextSize(u * 0.9f);
				p.setTextAlign(Paint.Align.CENTER);
				cv.drawText("♥", k[0], ground - k[1], p);
				p.setTextAlign(Paint.Align.LEFT);
			}
			// the blob
			float px = w * 0.2f, r = u * 0.55f, cy = ground - py - r;
			float sx = 1f + 0.25f * squash, sy = 1f - 0.2f * squash;
			cv.save();
			cv.scale(sx, sy, px, ground - py);
			p.setColor(LAV);
			cv.drawCircle(px, cy, r, p);
			p.setColor(0x33000000);
			cv.drawCircle(px, cy + r * 0.3f, r * 0.7f, p);
			p.setColor(LAV);
			cv.drawCircle(px, cy, r * 0.95f, p);
			p.setColor(0xFF2B1A55);
			cv.drawCircle(px - r * 0.35f, cy - r * 0.1f, r * 0.13f, p);
			cv.drawCircle(px + r * 0.35f, cy - r * 0.1f, r * 0.13f, p);
			p.setColor(0x99FF5FB0);
			cv.drawCircle(px - r * 0.6f, cy + r * 0.2f, r * 0.17f, p);
			cv.drawCircle(px + r * 0.6f, cy + r * 0.2f, r * 0.17f, p);
			p.setColor(PINK);
			p.setTextSize(r * 0.9f);
			p.setTextAlign(Paint.Align.CENTER);
			cv.drawText("♥", px, cy - r * 1.05f, p);
			p.setTextAlign(Paint.Align.LEFT);
			cv.restore();
			// fake stream chat
			p.setTextSize(Fonts.f(12));
			for (int i = 0; i < 3; i++) {
				int idx = ((int) (t / 2.5f) + i) % CHAT.length;
				float age = (t / 2.5f) % 1f;
				int a = (int) (255 * (i == 2 ? 1 - age : i == 0 ? age : 1) * 0.8f);
				p.setColor((a << 24) | 0x5EEAF2);
				cv.drawText("♥ " + CHAT[idx], w - Fonts.f(120), Fonts.f(52) + i * Fonts.f(16), p);
			}
			scan(cv);
			int shown = (int) (dist / (u * 0.5f));
			topBar(cv, "Blob Dash   " + shown + " m   ♥ " + hearts);
			if (over) overlay(cv, record ? "NEW BEST!" : "OH NO!", score + " m   best " + Progress.best(getContext(), id));
		}
	}

	// ------------------------------------------------------------ Snek
	static final class SnakeView extends GameView {
		private static final int COLS = 12;
		private int rows = 14, dirX, dirY, nextX, nextY, score;
		private final ArrayList<int[]> body = new ArrayList<>();
		private int fx, fy, sx = -1, sy = -1;
		private float tick, starLeft;
		private boolean record;

		SnakeView(Context c) {
			super(c, "snake", "Snek");
		}

		private float cell() {
			return Math.min(getWidth() / (float) COLS, (getHeight() - Fonts.f(34)) / (float) rows);
		}

		@Override
		void reset() {
			body.clear();
			body.add(new int[]{5, 7});
			body.add(new int[]{4, 7});
			body.add(new int[]{3, 7});
			dirX = 1;
			dirY = 0;
			nextX = 1;
			nextY = 0;
			score = 0;
			over = false;
			record = false;
			sx = sy = -1;
			starLeft = 0;
			food();
		}

		private void food() {
			for (int tries = 0; tries < 200; tries++) {
				fx = rnd.nextInt(COLS);
				fy = rnd.nextInt(rows);
				boolean hit = false;
				for (int[] b : body) if (b[0] == fx && b[1] == fy) hit = true;
				if (!hit) return;
			}
		}

		@Override
		void step(float dt) {
			if (getHeight() > 0) {
				int r = (int) ((getHeight() - Fonts.f(34)) / (getWidth() / (float) COLS));
				if (r != rows && r >= 8) {
					rows = r;
					if (body.get(0)[1] >= rows) reset();
				}
			}
			if (starLeft > 0) {
				starLeft -= dt;
				if (starLeft <= 0) sx = sy = -1;
			}
			tick += dt;
			float every = Math.max(0.08f, 0.2f - score * 0.003f);
			if (tick < every) return;
			tick = 0;
			dirX = nextX;
			dirY = nextY;
			int[] head = body.get(0);
			int nx = (head[0] + dirX + COLS) % COLS, ny = (head[1] + dirY + rows) % rows;
			for (int i = 0; i < body.size() - 1; i++) {
				int[] b = body.get(i);
				if (b[0] == nx && b[1] == ny) {
					record = Progress.score(getContext(), id, score);
					finish(score);
					return;
				}
			}
			body.add(0, new int[]{nx, ny});
			boolean ate = false;
			if (nx == fx && ny == fy) {
				score++;
				ate = true;
				food();
				if (score % 5 == 0 && sx < 0) {
					do {
						sx = rnd.nextInt(COLS);
						sy = rnd.nextInt(rows);
					} while (sx == fx && sy == fy);
					starLeft = 6f;
				}
			} else if (nx == sx && ny == sy) {
				score += 3;
				ate = true;
				sx = sy = -1;
			}
			if (!ate) body.remove(body.size() - 1);
		}

		@Override
		void key(int dx, int dy) {
			if (over) return;
			if (dx != 0 && dirX == 0) {
				nextX = dx;
				nextY = 0;
			} else if (dy != 0 && dirY == 0) {
				nextX = 0;
				nextY = dy;
			}
		}

		@Override
		void tap() {
			if (over) reset();
		}

		@Override
		protected void onDraw(Canvas cv) {
			int w = getWidth(), h = getHeight();
			backdrop(cv);
			float cs = cell(), ox = (w - cs * COLS) / 2f, oy = Fonts.f(34);
			// board
			p.setColor(0x33FFFFFF);
			cv.drawRoundRect(new RectF(ox, oy, ox + cs * COLS, oy + cs * rows), Fonts.f(8), Fonts.f(8), p);
			p.setColor(0x14FFFFFF);
			for (int x = 0; x < COLS; x++) for (int y = 0; y < rows; y++) {
				if ((x + y) % 2 == 0) cv.drawRect(ox + x * cs, oy + y * cs, ox + (x + 1) * cs, oy + (y + 1) * cs, p);
			}
			// food and star
			float pulse = 1f + 0.12f * (float) Math.sin(t * 6);
			p.setColor(PINK);
			p.setTextSize(cs * 0.95f * pulse);
			p.setTextAlign(Paint.Align.CENTER);
			cv.drawText("♥", ox + (fx + 0.5f) * cs, oy + (fy + 0.8f) * cs, p);
			if (sx >= 0) {
				p.setColor(YEL);
				cv.drawText("★", ox + (sx + 0.5f) * cs, oy + (sy + 0.8f) * cs, p);
			}
			p.setTextAlign(Paint.Align.LEFT);
			// body, lavender to cyan
			int n = body.size();
			for (int i = n - 1; i >= 0; i--) {
				int[] b = body.get(i);
				float f = n <= 1 ? 0 : i / (float) (n - 1);
				p.setColor(mix(LAV, CYAN, f));
				float rr = cs * (i == 0 ? 0.5f : 0.44f);
				cv.drawCircle(ox + (b[0] + 0.5f) * cs, oy + (b[1] + 0.5f) * cs, rr, p);
			}
			int[] hd = body.get(0);
			float hx = ox + (hd[0] + 0.5f) * cs, hy = oy + (hd[1] + 0.5f) * cs;
			p.setColor(0xFF2B1A55);
			cv.drawCircle(hx - cs * 0.17f + dirX * cs * 0.08f, hy - cs * 0.08f + dirY * cs * 0.08f, cs * 0.07f, p);
			cv.drawCircle(hx + cs * 0.17f + dirX * cs * 0.08f, hy - cs * 0.08f + dirY * cs * 0.08f, cs * 0.07f, p);
			p.setColor(0x99FF5FB0);
			cv.drawCircle(hx - cs * 0.3f, hy + cs * 0.12f, cs * 0.08f, p);
			cv.drawCircle(hx + cs * 0.3f, hy + cs * 0.12f, cs * 0.08f, p);
			scan(cv);
			topBar(cv, "Snek   ♥ " + score + "   best " + Progress.best(getContext(), id));
			if (over) overlay(cv, record ? "NEW BEST!" : "BONK!", score + " hearts   best " + Progress.best(getContext(), id));
		}
	}

	static int mix(int a, int b, float f) {
		int r = (int) (((a >> 16) & 255) * (1 - f) + ((b >> 16) & 255) * f);
		int g = (int) (((a >> 8) & 255) * (1 - f) + ((b >> 8) & 255) * f);
		int bl = (int) ((a & 255) * (1 - f) + (b & 255) * f);
		return 0xFF000000 | (r << 16) | (g << 8) | bl;
	}

	// ------------------------------------------------------------ Pop 2048
	static final class PopView extends GameView {
		private final int[][] g = new int[4][4];
		private int score, bestTile;
		private boolean record;

		PopView(Context c) {
			super(c, "t2048", "Pop 2048");
		}

		@Override
		void reset() {
			for (int[] r : g) java.util.Arrays.fill(r, 0);
			score = 0;
			bestTile = 0;
			over = false;
			record = false;
			add();
			add();
		}

		private void add() {
			List<int[]> free = new ArrayList<>();
			for (int y = 0; y < 4; y++) for (int x = 0; x < 4; x++) if (g[y][x] == 0) free.add(new int[]{x, y});
			if (free.isEmpty()) return;
			int[] c = free.get(rnd.nextInt(free.size()));
			g[c[1]][c[0]] = rnd.nextInt(10) == 0 ? 4 : 2;
		}

		@Override
		void step(float dt) {
		}

		/** Slides one line towards index 0; returns true when something changed. */
		private boolean slide(int[] line) {
			int[] out = new int[4];
			int n = 0;
			boolean merged = false;
			for (int v : line) {
				if (v == 0) continue;
				if (n > 0 && out[n - 1] == v && !merged) {
					out[n - 1] = v * 2;
					score += v * 2;
					merged = true;
				} else {
					out[n++] = v;
					merged = false;
				}
			}
			boolean ch = false;
			for (int i = 0; i < 4; i++) {
				if (line[i] != out[i]) ch = true;
				line[i] = out[i];
			}
			return ch;
		}

		@Override
		void key(int dx, int dy) {
			if (over) return;
			boolean moved = false;
			for (int i = 0; i < 4; i++) {
				int[] line = new int[4];
				for (int k = 0; k < 4; k++) {
					int idx = (dx > 0 || dy > 0) ? 3 - k : k;
					line[k] = dx != 0 ? g[i][idx] : g[idx][i];
				}
				if (slide(line)) moved = true;
				for (int k = 0; k < 4; k++) {
					int idx = (dx > 0 || dy > 0) ? 3 - k : k;
					if (dx != 0) g[i][idx] = line[k];
					else g[idx][i] = line[k];
				}
			}
			if (!moved) return;
			add();
			for (int[] r : g) for (int v : r) bestTile = Math.max(bestTile, v);
			if (!canMove()) {
				record = Progress.score(getContext(), id, bestTile);
				finish(bestTile);
			}
			invalidate();
		}

		private boolean canMove() {
			for (int y = 0; y < 4; y++) for (int x = 0; x < 4; x++) {
				if (g[y][x] == 0) return true;
				if (x < 3 && g[y][x] == g[y][x + 1]) return true;
				if (y < 3 && g[y][x] == g[y + 1][x]) return true;
			}
			return false;
		}

		@Override
		void tap() {
			if (over) reset();
		}

		private int tileColor(int v) {
			switch (v) {
				case 2: return LAV;
				case 4: return CYAN;
				case 8: return PINK;
				case 16: return YEL;
				case 32: return mix(PINK, YEL, 0.5f);
				case 64: return mix(CYAN, LAV, 0.5f);
				default: return mix(PINK, LAV, 0.4f + Math.min(0.5f, v / 4096f));
			}
		}

		@Override
		protected void onDraw(Canvas cv) {
			int w = getWidth(), h = getHeight();
			backdrop(cv);
			float side = Math.min(w - Fonts.f(24), h - Fonts.f(90));
			float ox = (w - side) / 2f, oy = Fonts.f(48), gap = side * 0.03f, cs = (side - gap * 5) / 4f;
			p.setColor(0x44FFFFFF);
			cv.drawRoundRect(new RectF(ox, oy, ox + side, oy + side), Fonts.f(12), Fonts.f(12), p);
			for (int y = 0; y < 4; y++) for (int x = 0; x < 4; x++) {
				float l = ox + gap + x * (cs + gap), tp = oy + gap + y * (cs + gap);
				RectF r = new RectF(l, tp, l + cs, tp + cs);
				int v = g[y][x];
				p.setColor(v == 0 ? 0x22FFFFFF : tileColor(v));
				cv.drawRoundRect(r, Fonts.f(10), Fonts.f(10), p);
				if (v != 0) {
					p.setColor(0xFF2B1A55);
					String s = String.valueOf(v);
					p.setTextSize(cs * (s.length() <= 2 ? 0.5f : s.length() == 3 ? 0.4f : 0.3f));
					p.setTextAlign(Paint.Align.CENTER);
					cv.drawText(s, r.centerX(), r.centerY() + p.getTextSize() * 0.35f, p);
					p.setTextAlign(Paint.Align.LEFT);
				}
			}
			p.setColor(DIM);
			p.setTextSize(Fonts.f(13));
			p.setTextAlign(Paint.Align.CENTER);
			cv.drawText("swipe to slide and join the same numbers", w / 2f, oy + side + Fonts.f(24), p);
			p.setTextAlign(Paint.Align.LEFT);
			scan(cv);
			topBar(cv, "Pop 2048   score " + score + "   best " + Progress.best(getContext(), id));
			if (over) overlay(cv, record ? "NEW BEST!" : "NO MOVES!", "biggest " + bestTile + "   best " + Progress.best(getContext(), id));
		}
	}
}
