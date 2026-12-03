package dev.nexora.core.larp;

import dev.nexora.core.Module;
import dev.nexora.core.Nexora;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * The pretend money behind Bitcoin Larp: a made-up price, wallet and mining rig. Nothing here reads
 * a real market, connects to anything, mines anything or touches real money. Every widget that
 * shows these numbers labels them as fake or simulated.
 */
public final class Larp {
    public static final int HALVING_CYCLE = 2_100, CANDLES = 32, TICKS_PER_CANDLE = 6, TICK_MS = 500, POPUP_MS = 3200, MAX_POPUPS = 3;
    private static final double BASE_PRICE = 64_000, BLOCK_REWARD = 0.003125;

    public static final class Candle {
        public double open, high, low, close;
        Candle(double price) { open = high = low = close = price; }
        void add(double price) { close = price; high = Math.max(high, price); low = Math.min(low, price); }
    }

    public static final class Popup {
        public final double amount;
        /** A market alert has a headline instead of an amount. */
        public final String headline;
        public final String reason;
        public final long at;
        Popup(double amount, String headline, String reason, long at) {
            this.amount = amount; this.headline = headline; this.reason = reason; this.at = at;
        }
    }

    private final Nexora nx;
    private final Random random;
    private final List<Candle> candles = new ArrayList<>();
    private final List<Popup> popups = new ArrayList<>();
    private double price = BASE_PRICE, earned, blockProgress;
    private int ticks, blocks, pendingKills;
    private long last = -1, owed, sincePayday, passed, quiet = 10_000;

    public Larp(Nexora nx) { this(nx, new Random()); }

    public Larp(Nexora nx, Random random) {
        this.nx = nx;
        this.random = random;
        candles.add(new Candle(price));
        // Some history, so the chart is not empty when first switched on.
        for (int i = 1; i < CANDLES * TICKS_PER_CANDLE; i++) trade();
    }

    /** Safe to call from several places each frame: only real elapsed time moves things on. */
    public void advance(long nowMs) {
        long elapsed = last < 0 ? 0 : Math.max(0, Math.min(5000, nowMs - last));
        last = nowMs;
        for (; pendingKills > 0; pendingKills--) pay("Elimination bonus", nowMs);
        for (int i = popups.size() - 1; i >= 0; i--) {
            long age = nowMs - popups.get(i).at;
            if (age >= POPUP_MS || age < 0) popups.remove(i);
        }
        Module payday = nx.modules.get("pay_day");
        if (payday.enabled && payday.on("random")) {
            sincePayday += elapsed;
            if (sincePayday >= payday.num("every") * 1000) {
                sincePayday = 0;
                pay("Surprise pay day", nowMs);
            }
        } else sincePayday = 0;
        owed += elapsed;
        passed += elapsed;
        for (; owed >= TICK_MS; owed -= TICK_MS) {
            trade();
            mine(nowMs);
            alert(nowMs);
        }
    }

    private void trade() {
        // A random walk that is gently pulled back, so it cannot run off to silly values.
        price *= 1 + random.nextGaussian() * 0.0028;
        price += (BASE_PRICE - price) * 0.002;
        if (++ticks % TICKS_PER_CANDLE == 0) {
            candles.add(new Candle(price));
            if (candles.size() > CANDLES) candles.remove(0);
        } else candles.get(candles.size() - 1).add(price);
    }

    private void mine(long nowMs) {
        Module rig = nx.modules.get("mining_rig");
        if (!rig.enabled) return;
        // More pretend rigs find pretend blocks a little faster: about a minute each with four.
        blockProgress += TICK_MS / 1000.0 / 60 * Math.sqrt(rig.num("rigs") / 4);
        if (blockProgress < 1) return;
        blockProgress -= 1;
        blocks++;
        earned += BLOCK_REWARD;
        if (nx.modules.get("pay_day").enabled) popup(BLOCK_REWARD, "Pretend block mined", nowMs);
    }

    private void pay(String reason, long nowMs) {
        double amount = Math.round((0.001 + random.nextDouble() * 0.049) * 10_000) / 10_000.0;
        earned += amount;
        popup(amount, reason, nowMs);
    }

    private void popup(double amount, String reason, long nowMs) {
        add(new Popup(amount, null, reason, nowMs));
    }

    private void add(Popup popup) {
        popups.add(popup);
        if (popups.size() > MAX_POPUPS) popups.remove(0);
    }

    /** Shouts when the made-up price jumps or drops, at most once every half minute. */
    private void alert(long nowMs) {
        Module payday = nx.modules.get("pay_day");
        if (quiet > 0) { quiet -= TICK_MS; return; }
        if (!payday.enabled || !payday.on("alerts")) return;
        double move = momentum();
        if (Math.abs(move) < 1.2) return;
        add(new Popup(0, move > 0 ? "TO THE MOON" : "REKT",
                move > 0 ? "The fake price is pumping" : "The fake price is dumping", nowMs));
        quiet = 30_000;
    }

    /** Percent change over the last few candles. */
    public double momentum() { return (price / candles.get(Math.max(0, candles.size() - 7)).open - 1) * 100; }

    /** A made-up mood from 0 (extreme fear) to 100 (extreme greed), led by the pretend price. */
    public int mood() {
        return (int) Math.round(Math.max(0, Math.min(100, 50 + momentum() * 22 + change() * 6)));
    }

    public static String moodName(int mood) {
        return mood < 25 ? "Extreme Fear" : mood < 45 ? "Fear" : mood <= 55 ? "Neutral" : mood <= 75 ? "Greed" : "Extreme Greed";
    }

    /** Pretend blocks left until the pretend reward halves; one passes every few seconds of play. */
    public int blocksToHalving() { return HALVING_CYCLE - (int) (passed / 8_000 % HALVING_CYCLE); }

    /** In May 2010, 10,000 BTC famously paid for two pizzas. */
    public static double pizzas(double bitcoin) { return bitcoin / 5_000; }

    private static final String[] HEADLINES = {
        "Villager now accepts BTC, still wants 32 emeralds",
        "Creeper blows up cold wallet, owner says it was never warm",
        "Local pig discovers diamond hands, has no hands",
        "Enderman steals one block from blockchain",
        "Steve buys the dip, falls into the dip",
        "Skeleton HODLs so long only bones remain",
        "Wandering trader launches coin, wanders off",
        "Miner digs straight down, calls it a strategy",
    };

    /** The same silly headline for eight seconds, then the next. */
    public static String headline(long nowMs) { return HEADLINES[(int) (Math.abs(nowMs / 8_000) % HEADLINES.length)]; }

    /** A target the player hit was eliminated. */
    public void eliminated() {
        Module payday = nx.modules.get("pay_day");
        if (payday.enabled && payday.on("kills") && !nx.effectsPaused()) pendingKills = Math.min(MAX_POPUPS, pendingKills + 1);
    }

    public List<Candle> candles() { return candles; }
    public List<Popup> popups() { return popups; }
    public double price() { return price; }
    /** Change across the candles on screen, in percent. */
    public double change() { return (price / candles.get(0).open - 1) * 100; }
    /** True while the made-up price is climbing quickly. */
    public boolean pumping() {
        int from = Math.max(0, candles.size() - 4);
        return price > candles.get(from).open * 1.006;
    }
    public double balance() {
        return Double.parseDouble(nx.modules.get("larp_wallet").pick("start")) + earned;
    }
    public int blocks() { return blocks; }
    public double blockProgress() { return blockProgress; }
    /** Made-up terahashes per second, with a little flicker. */
    public int hashrate() {
        double rigs = nx.modules.get("mining_rig").num("rigs");
        return (int) Math.round(rigs * 118 * (1 + 0.02 * Math.sin(ticks * 0.7)));
    }

    public static String rank(double balance) {
        return balance >= 1000 ? "Whale" : balance >= 100 ? "Shark" : balance >= 21 ? "Dolphin"
                : balance >= 10 ? "Fish" : balance >= 1 ? "Crab" : "Shrimp";
    }

    public static String coins(double amount) { return String.format(Locale.ROOT, "%.5f", amount); }

    public static String dollars(double amount) { return String.format(Locale.ROOT, "$%,d", Math.round(amount)); }
}
