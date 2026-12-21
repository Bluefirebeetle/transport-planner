package com.bluefirebeetle.transportplanner.engine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Load planning engine: works out how many vehicles a cargo list needs and how each one is loaded.
 *
 * Positions: flat = as listed (height up); vertical = stood on end or on its side;
 * inclined = tilted across the deck by an angle. All sizes inside the engine are metres and kilograms.
 */
public final class Planner {
    public static final double E = 1e-9;

    /* ------------------------------------------------------------------ data */

    /** One cargo line. Sizes in cm, weight per piece in kg (as the user enters them). */
    public static final class Item {
        public String d = "";
        public double q, l, w, h, kg, ms = 1, cap, ang = 30;
        public boolean st, rot = true, pf = true, pv, pi, aa;
    }

    /** One vehicle type. Deck sizes in metres, payload in kg, optional cost per trip. */
    public static final class Vehicle {
        public String name = "";
        public boolean own, on = true;
        public double count, L, W, H, kg, cost;
        public String preset;
    }

    /** A way a piece can sit on the deck. bd = box size [along length, across, up] before tilt. */
    public static final class Orient {
        public String m;            // "flat", "vert" or "incl"
        public double[] bd;
        public double fl, fw, h, t; // footprint length x width, height of one piece, tilt in radians
        public int deg;
        public boolean st;
    }

    static final class Col {
        int i, n;
        double l, w, kg;
        boolean rot;
        Orient o;

        Col copy() {
            Col c = new Col();
            c.i = i; c.n = n; c.l = l; c.w = w; c.kg = kg; c.rot = rot; c.o = o;
            return c;
        }
    }

    static final class Rect {
        double x, y, w, h;

        Rect(double x, double y, double w, double h) { this.x = x; this.y = y; this.w = w; this.h = h; }
    }

    /** A stack of n pieces of item i placed at (x, y) on the deck, or on top of another item when z > 0. */
    public static final class Place {
        public double x, y, w, h, z;
        public int i, n, on = -1;
        public Orient o;
        public boolean r;

        public Place copy() {
            Place p = new Place();
            p.x = x; p.y = y; p.w = w; p.h = h; p.z = z; p.i = i; p.n = n; p.on = on; p.o = o; p.r = r;
            return p;
        }
    }

    static final class Top {
        List<Rect> free = new ArrayList<>();
        double cap, z;
        int base;
    }

    /** One vehicle load. pl = pieces on the deck floor, up = pieces sitting on top of other items. */
    public static final class Load {
        public Vehicle v;
        public double kg;
        List<Rect> free = new ArrayList<>();
        public List<Place> pl = new ArrayList<>();
        public List<Place> up = new ArrayList<>();
        List<Top> tops = new ArrayList<>();

        public List<Place> all() {
            List<Place> a = new ArrayList<>(pl);
            a.addAll(up);
            return a;
        }
    }

    public static final class PlanResult {
        public Vehicle main;
        public List<Load> loads = new ArrayList<>();
        public List<Integer> nofit = new ArrayList<>();
        public double cost;
    }

    /** Identical loads next to each other are grouped: "Loads 2-4". */
    public static final class Group {
        public Load b;
        public int count = 1, from;
        String sig;
    }

    public static final class Balance {
        public double x, y, front, rear, left, right;
        public List<String> warnings = new ArrayList<>();
    }

    public static final class Stats {
        public double kgp, ap, len;
    }

    public static final class Mix {
        public Vehicle v;
        public int n;
    }

    public static final class Alt {
        public String key;
        public PlanResult p;
    }

    public static final class InclineTip {
        public Vehicle v;
        public int lo, hi;
    }

    /** Angle advice for one vehicle (Suggest angle). */
    public static final class AngleAdvice {
        public Vehicle v;
        public boolean tooHeavy, fitsFlat, fitsInclined;
        public int lo, hi, suggested;
    }

    /** Everything the Plan screen needs. */
    public static final class Result {
        public List<Vehicle> vehicles;
        public List<PlanResult> plans;
        public PlanResult best;
        public List<Mix> mix;
        public List<Alt> alts = new ArrayList<>();
        public List<Group> groups;
        public boolean withCost, costMode;
        public List<Vehicle> noCost = new ArrayList<>();
        public double totalKg, cost;
        public int totalPieces;
    }

    /* ------------------------------------------------------------------ state */

    private final List<Item> C;
    private final boolean centre;
    private boolean costMode;

    /**
     * @param cargo  the cargo list
     * @param centre true = part loads in the middle of the deck, false = against the front (headboard)
     */
    public Planner(List<Item> cargo, boolean centre) {
        this.C = cargo;
        this.centre = centre;
    }

    public Item item(int i) { return C.get(i); }

    /* ------------------------------------------------------------------ scoring */

    /** Ranking without money: fewest trips first; on a tie, owned before hired, then smaller vehicles. */
    static double sc(Vehicle v) { return 1000 + (v.own ? 0 : 500) + v.kg / 100; }

    public static double vcost(Vehicle v) { return Math.max(0, v.cost); }

    double score(Vehicle v) { return costMode ? vcost(v) + sc(v) * 1e-6 : sc(v); }

    public static double planCost(PlanResult p) {
        double c = 0;
        for (Load b : p.loads) c += vcost(b.v);
        return c;
    }

    /* ------------------------------------------------------------------ orientations */

    static double[] tiltDims(double w, double h, double deg) {
        double t = deg * Math.PI / 180, c = Math.cos(t), s = Math.sin(t);
        return new double[]{w * c + h * s, w * s + h * c, t};
    }

    /** Range of incline angles (degrees) at which a piece fits the vehicle's width and height, or null. */
    public static int[] angRange(double len, double w, double h, Vehicle v) {
        Integer lo = null, hi = null;
        if (len > v.L + E) return null;
        for (int d = 1; d <= 89; d++) {
            double[] k = tiltDims(w, h, d);
            if (k[0] <= v.W + E && k[1] <= v.H + E) {
                if (lo == null) lo = d;
                hi = d;
            }
        }
        return lo == null ? null : new int[]{lo, hi};
    }

    List<Orient> orients(Item it, Vehicle v) {
        double l = it.l / 100, w = it.w / 100, h = it.h / 100;
        List<Orient> out = new ArrayList<>();
        boolean pf = it.pf, pv = it.pv, pi = it.pi;
        if (pf || (!pv && !pi)) out.add(orient("flat", new double[]{l, w, h}, l, w, h, 0, 0, it.st));
        if (pv) {
            out.add(orient("vert", new double[]{l, h, w}, l, h, w, 0, 0, it.st));
            out.add(orient("vert", new double[]{w, h, l}, w, h, l, 0, 0, it.st));
        }
        if (pi) {
            List<double[]> bases = new ArrayList<>();
            bases.add(new double[]{l, w, h});
            if (it.rot) bases.add(new double[]{w, l, h});
            for (double[] bd : bases) {
                long rd = Math.round(it.ang);
                int deg = (int) Math.min(Math.max(rd == 0 ? 30 : rd, 1), 89);
                if (it.aa) {
                    int[] r = v == null ? null : angRange(bd[0], bd[1], bd[2], v);
                    if (r == null) continue;
                    deg = Math.min(r[0] + 5, r[1]);
                }
                double[] k = tiltDims(bd[1], bd[2], deg);
                Orient o = orient("incl", bd, bd[0], k[0], k[1], k[2], deg, false);
                out.add(o);
            }
        }
        return out;
    }

    private static Orient orient(String m, double[] bd, double fl, double fw, double h, double t, int deg, boolean st) {
        Orient o = new Orient();
        o.m = m; o.bd = bd; o.fl = fl; o.fw = fw; o.h = h; o.t = t; o.deg = deg; o.st = st;
        return o;
    }

    static boolean oFits(Orient o, Item it, Vehicle v) {
        boolean a = o.fl <= v.L + E && o.fw <= v.W + E;
        boolean b = it.rot && o.fw <= v.L + E && o.fl <= v.W + E;
        return (a || b) && o.h <= v.H + E && it.kg <= v.kg + E;
    }

    static int perCol(Orient o, Item it, Vehicle v) {
        if (!o.st) return 1;
        double msF = Math.floor(it.ms);
        double a = msF > 0 ? msF : 999;
        double b = Math.floor(v.H / o.h + E);
        double c = it.kg > 0 ? Math.floor(v.kg / it.kg + E) : 999;
        return (int) Math.max(1, Math.min(Math.min(a, b), c));
    }

    Orient bestO(Item it, Vehicle v) {
        Orient best = null;
        double bs = -1;
        for (Orient o : orients(it, v)) {
            if (!oFits(o, it, v)) continue;
            double g1 = Math.floor(v.L / o.fl + E) * Math.floor(v.W / o.fw + E);
            double g2 = it.rot ? Math.floor(v.L / o.fw + E) * Math.floor(v.W / o.fl + E) : 0;
            double fp = Math.max(g1, g2);
            double s = perCol(o, it, v) * fp - ("flat".equals(o.m) ? 0 : 0.01);
            if (s > bs) { bs = s; best = o; }
        }
        return best;
    }

    public boolean fits(Item it, Vehicle v) { return bestO(it, v) != null; }

    List<Col> cols(int i, Vehicle v, int qty) {
        Item it = C.get(i);
        Orient o = bestO(it, v);
        int per = perCol(o, it, v);
        List<Col> out = new ArrayList<>();
        int left = qty;
        while (left > 0) {
            int n = Math.min(per, left);
            Col c = new Col();
            c.i = i; c.n = n; c.l = o.fl; c.w = o.fw; c.kg = n * it.kg; c.rot = it.rot; c.o = o;
            out.add(c);
            left -= n;
        }
        return out;
    }

    /* ------------------------------------------------------------------ free-rectangle packing */

    private static final class Fit {
        double s, x, y, w, h;
        boolean r;
    }

    /** Lowest-left free spot for an l x w footprint; used for the deck floor and for the top of strong items. */
    static Fit fitRect(List<Rect> free, double l, double w, boolean rot) {
        Fit best = null;
        for (Rect r : free) {
            double[][] o = (rot && Math.abs(l - w) > E) ? new double[][]{{l, w, 0}, {w, l, 1}} : new double[][]{{l, w, 0}};
            for (double[] k : o) {
                double ow = k[0], oh = k[1];
                if (ow <= r.w + E && oh <= r.h + E) {
                    double s = (r.x + ow) * 1000 + r.y;
                    if (best == null || s < best.s) {
                        best = new Fit();
                        best.s = s; best.x = r.x; best.y = r.y; best.w = ow; best.h = oh; best.r = k[2] == 1;
                    }
                }
            }
        }
        return best;
    }

    static List<Rect> cutFree(List<Rect> free, Place p) {
        List<Rect> nf = new ArrayList<>();
        for (Rect r : free) {
            if (p.x >= r.x + r.w - E || p.x + p.w <= r.x + E || p.y >= r.y + r.h - E || p.y + p.h <= r.y + E) {
                nf.add(r);
                continue;
            }
            if (p.x > r.x + E) nf.add(new Rect(r.x, r.y, p.x - r.x, r.h));
            if (p.x + p.w < r.x + r.w - E) nf.add(new Rect(p.x + p.w, r.y, r.x + r.w - p.x - p.w, r.h));
            if (p.y > r.y + E) nf.add(new Rect(r.x, r.y, r.w, p.y - r.y));
            if (p.y + p.h < r.y + r.h - E) nf.add(new Rect(r.x, p.y + p.h, r.w, r.y + r.h - p.y - p.h));
        }
        List<Rect> out = new ArrayList<>();
        for (int i = 0; i < nf.size(); i++) {
            Rect a = nf.get(i);
            boolean drop = false;
            for (int j = 0; j < nf.size() && !drop; j++) {
                if (j == i) continue;
                Rect o = nf.get(j);
                boolean inside = a.x >= o.x - E && a.y >= o.y - E && a.x + a.w <= o.x + o.w + E && a.y + a.h <= o.y + o.h + E;
                boolean same = Math.abs(a.x - o.x) < E && Math.abs(a.y - o.y) < E && Math.abs(a.w - o.w) < E && Math.abs(a.h - o.h) < E;
                if (inside && (j < i || !same)) drop = true;
            }
            if (!drop) out.add(a);
        }
        return out;
    }

    static Load newBin(Vehicle v) {
        Load b = new Load();
        b.v = v;
        b.free.add(new Rect(0, 0, v.L, v.W));
        return b;
    }

    boolean tryPlace(Load b, Col c) {
        Fit f = fitRect(b.free, c.l, c.w, c.rot);
        if (f == null) return false;
        Place p = new Place();
        p.x = f.x; p.y = f.y; p.w = f.w; p.h = f.h; p.i = c.i; p.n = c.n; p.o = c.o; p.r = f.r; p.z = 0;
        b.free = cutFree(b.free, p);
        b.pl.add(p);
        b.kg += c.kg;
        double cap = C.get(c.i).cap;
        if (cap > 0 && !"incl".equals(c.o.m)) {
            Top t = new Top();
            t.free.add(new Rect(p.x, p.y, p.w, p.h));
            t.cap = cap;
            t.z = c.n * c.o.h;
            t.base = c.i;
            b.tops.add(t);
        }
        return true;
    }

    /** Mixed stacking: put as many pieces of column c as allowed on top of a strong item already on the deck (one layer). */
    int tryTop(Load b, Col c) {
        if ("incl".equals(c.o.m) || b.tops.isEmpty()) return 0;
        Vehicle v = b.v;
        double pk = C.get(c.i).kg, ph = c.o.h;
        Top bt = null;
        Fit bf = null;
        int bn = 0;
        for (Top t : b.tops) {
            if (bt != null && t.z >= bt.z) continue;
            int nH = (int) Math.floor((v.H - t.z) / ph + E);
            int nW = pk > 0 ? (int) Math.floor(Math.min(t.cap, v.kg - b.kg) / pk + E) : c.n;
            int n = Math.min(c.n, Math.min(nH, nW));
            if (n < 1) continue;
            Fit f = fitRect(t.free, c.l, c.w, c.rot);
            if (f != null) { bt = t; bf = f; bn = n; }
        }
        if (bt == null) return 0;
        Place p = new Place();
        p.x = bf.x; p.y = bf.y; p.w = bf.w; p.h = bf.h; p.i = c.i; p.n = bn; p.o = c.o; p.r = bf.r; p.z = bt.z; p.on = bt.base;
        bt.free = cutFree(bt.free, p);
        bt.cap -= bn * pk;
        b.kg += bn * pk;
        b.up.add(p);
        return bn;
    }

    List<Load> pack(List<Col> cs, Vehicle v) {
        List<Col> sorted = new ArrayList<>(cs);
        Collections.sort(sorted, (a, b) -> {
            int k = Double.compare(b.l * b.w, a.l * a.w);
            return k != 0 ? k : Double.compare(b.kg, a.kg);
        });
        List<Load> bins = new ArrayList<>();
        Map<String, Integer> ptr = new HashMap<>();
        /* bins only fill up, so a bin that refuses a column never accepts an identical one later:
           each column type keeps a pointer to the first bin worth trying */
        for (Col c0 : sorted) {
            Col c = c0.copy();
            String sig = c.i + "|" + c.n;
            int j = ptr.containsKey(sig) ? ptr.get(sig) : 0;
            while (c.n > 0) {
                if (j >= bins.size()) {
                    Load b = newBin(v);
                    tryPlace(b, c);
                    bins.add(b);
                    break;
                }
                Load b = bins.get(j);
                if (b.kg + c.kg <= v.kg + E && tryPlace(b, c)) break;
                int k = tryTop(b, c);
                if (k > 0) {
                    c.n -= k;
                    c.kg = c.n * C.get(c.i).kg;
                    continue;
                }
                j++;
            }
            ptr.put(sig, j);
        }
        return bins;
    }

    static List<Load> clonePack(List<Load> r) {
        List<Load> out = new ArrayList<>();
        for (Load b : r) {
            Load n = new Load();
            n.v = b.v; n.kg = b.kg;
            for (Place p : b.pl) n.pl.add(p.copy());
            for (Place p : b.up) n.up.add(p.copy());
            out.add(n);
        }
        return out;
    }

    static String sigOf(Load b) {
        StringBuilder s = new StringBuilder(b.v.name).append('#');
        boolean first = true;
        for (Place p : b.all()) {
            if (!first) s.append(';');
            first = false;
            s.append(p.i).append(',').append(p.n).append(',').append(p.o.m).append(',')
                    .append(String.format(Locale.US, "%.3f,%.3f,%.3f,%.3f", p.x, p.y, p.w, p.z));
        }
        return s.toString();
    }

    public static List<Group> groupLoads(List<Load> loads) {
        List<Group> out = new ArrayList<>();
        for (Load b : loads) {
            String s = sigOf(b);
            Group last = out.isEmpty() ? null : out.get(out.size() - 1);
            if (last != null && last.sig.equals(s)) last.count++;
            else {
                Group g = new Group();
                g.sig = s; g.b = b;
                out.add(g);
            }
        }
        int n = 1;
        for (Group g : out) { g.from = n; n += g.count; }
        return out;
    }

    /** Pieces per item in a load, item order. */
    public static TreeMap<Integer, Integer> counts(Load b) {
        TreeMap<Integer, Integer> m = new TreeMap<>();
        for (Place p : b.all()) m.put(p.i, (m.containsKey(p.i) ? m.get(p.i) : 0) + p.n);
        return m;
    }

    List<Load> packItems(TreeMap<Integer, Integer> m, Vehicle v) {
        List<Col> cs = new ArrayList<>();
        for (Map.Entry<Integer, Integer> e : m.entrySet()) cs.addAll(cols(e.getKey(), v, e.getValue()));
        return pack(cs, v);
    }

    /* ------------------------------------------------------------------ weight balance */

    double pkg(Place p) { return p.n * C.get(p.i).kg; }

    private double[] cog(Load b) {
        double t = 0, x = 0, y = 0;
        for (Place p : b.all()) {
            double k = pkg(p);
            t += k; x += k * (p.x + p.w / 2); y += k * (p.y + p.h / 2);
        }
        return t > 0 ? new double[]{t, x / t, y / t} : null;
    }

    static double clamp(double a, double lo, double hi) { return Math.min(Math.max(a, lo), hi); }

    Load balance(Load b) {
        Vehicle v = b.v;
        double[] c = cog(b);
        if (c == null || b.pl.isEmpty()) return b;
        double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, minY = Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
        for (Place p : b.pl) {
            minX = Math.min(minX, p.x); maxX = Math.max(maxX, p.x + p.w);
            minY = Math.min(minY, p.y); maxY = Math.max(maxY, p.y + p.h);
        }
        /* if the heavy end ended up at the back, mirror the layout lengthwise so it sits towards the cab */
        if (c[1] > (minX + maxX) / 2 + 1e-6) {
            Load m = new Load();
            m.v = b.v; m.kg = b.kg;
            for (Place p : b.pl) { Place q = p.copy(); q.x = minX + maxX - p.x - p.w; m.pl.add(q); }
            for (Place p : b.up) { Place q = p.copy(); q.x = minX + maxX - p.x - p.w; m.up.add(q); }
            b = m;
            c = cog(b);
        }
        double dy = clamp(v.W / 2 - c[2], -minY, v.W - maxY);
        double dx = centre ? clamp(v.L / 2 - c[1], -minX, v.L - maxX) : 0;
        if (Math.abs(dx) < 1e-6 && Math.abs(dy) < 1e-6) return b;
        Load s = new Load();
        s.v = b.v; s.kg = b.kg;
        for (Place p : b.pl) { Place q = p.copy(); q.x += dx; q.y += dy; s.pl.add(q); }
        for (Place p : b.up) { Place q = p.copy(); q.x += dx; q.y += dy; s.up.add(q); }
        return s;
    }

    /** Driver faces the cab (left in the top view); y grows downward in the drawing, so the driver's left is the lower half. */
    public Balance balStats(Load b) {
        Vehicle v = b.v;
        double[] c = cog(b);
        if (c == null) return null;
        double fr = 0, lf = 0;
        for (Place p : b.all()) {
            double k = pkg(p);
            fr += k * clamp((v.L / 2 - p.x) / p.w, 0, 1);
            lf += k * clamp((p.y + p.h - v.W / 2) / p.h, 0, 1);
        }
        Balance r = new Balance();
        r.x = c[1]; r.y = c[2];
        r.front = fr / c[0] * 100; r.left = lf / c[0] * 100;
        r.rear = 100 - r.front; r.right = 100 - r.left;
        if (r.rear > 60) r.warnings.add("rear heavy");
        if (Math.max(r.left, r.right) > 60) r.warnings.add((r.left > r.right ? "left" : "right") + " side heavy");
        return r;
    }

    public static Stats stats(Load b) {
        double area = 0, len = 0;
        for (Place p : b.pl) { area += p.w * p.h; len = Math.max(len, p.x + p.w); }
        Stats s = new Stats();
        s.kgp = b.kg / b.v.kg * 100;
        s.ap = area / (b.v.L * b.v.W) * 100;
        s.len = len;
        return s;
    }

    /* ------------------------------------------------------------------ planning */

    PlanResult plan(Vehicle main, List<Vehicle> VV, List<Integer> items) {
        LinkedHashMap<Vehicle, TreeMap<Integer, Integer>> groups = new LinkedHashMap<>();
        PlanResult res = new PlanResult();
        res.main = main;
        for (int i : items) {
            Item it = C.get(i);
            Vehicle v = null;
            if (fits(it, main)) v = main;
            else {
                for (Vehicle x : VV) if (fits(it, x) && (v == null || score(x) < score(v))) v = x;
            }
            if (v == null) { res.nofit.add(i); continue; }
            if (!groups.containsKey(v)) groups.put(v, new TreeMap<>());
            groups.get(v).put(i, (int) Math.round(it.q));
        }
        List<Load> loads = new ArrayList<>();
        for (Map.Entry<Vehicle, TreeMap<Integer, Integer>> e : groups.entrySet()) loads.addAll(packItems(e.getValue(), e.getKey()));
        /* try to carry each load on cheaper (or smaller) vehicles instead */
        Map<String, List<Load>> memo = new HashMap<>();
        List<Load> out = new ArrayList<>();
        for (Load b : loads) {
            TreeMap<Integer, Integer> m = counts(b);
            String key = VV.indexOf(b.v) + m.toString() + costMode;
            if (memo.containsKey(key)) {
                List<Load> r = memo.get(key);
                if (r != null) out.addAll(clonePack(r)); else out.add(b);
                continue;
            }
            List<Load> best = null;
            double bc = score(b.v);
            for (Vehicle s : VV) {
                if (s == b.v || score(s) >= bc) continue;
                boolean all = true;
                for (int k : m.keySet()) if (!fits(C.get(k), s)) { all = false; break; }
                if (!all) continue;
                List<Load> r = packItems(m, s);
                double c = r.size() * score(s);
                if (c < bc) { best = r; bc = c; }
            }
            memo.put(key, best);
            if (best != null) out.addAll(clonePack(best)); else out.add(b);
        }
        final List<Vehicle> vv = VV;
        Collections.sort(out, (a, b) -> vv.indexOf(b.v) - vv.indexOf(a.v));
        for (Load b : out) res.loads.add(balance(b));
        double cost = 0;
        for (Load b : res.loads) cost += score(b.v);
        res.cost = cost;
        return res;
    }

    public static List<Mix> mix(PlanResult p, List<Vehicle> VV) {
        List<Mix> out = new ArrayList<>();
        for (Vehicle v : VV) {
            int n = 0;
            for (Load b : p.loads) if (b.v == v) n++;
            if (n > 0) { Mix x = new Mix(); x.v = v; x.n = n; out.add(x); }
        }
        return out;
    }

    /** Usable cargo lines: quantity at least 1, all sizes above zero. */
    public List<Integer> usableItems() {
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < C.size(); i++) {
            Item c = C.get(i);
            if (c.q >= 1 && c.l > 0 && c.w > 0 && c.h > 0 && c.kg >= 0) out.add(i);
        }
        return out;
    }

    public static List<Vehicle> usableVehicles(List<Vehicle> V) {
        List<Vehicle> out = new ArrayList<>();
        for (Vehicle v : V) if (v.on && v.L > 0 && v.W > 0 && v.H > 0 && v.kg > 0) out.add(v);
        return out;
    }

    /**
     * Plans the cargo on every vehicle type, ranks the plans and returns the best one with the alternatives.
     * @param rankByCost true = "Lowest cost" ranking (only used when at least one vehicle has a cost)
     */
    public Result compute(List<Vehicle> allVehicles, boolean rankByCost) {
        List<Vehicle> VV = usableVehicles(allVehicles);
        List<Integer> items = usableItems();
        if (VV.isEmpty() || items.isEmpty()) return null;
        Result R = new Result();
        R.vehicles = VV;
        for (Vehicle v : VV) if (vcost(v) > 0) R.withCost = true;
        costMode = R.withCost && rankByCost;
        R.costMode = costMode;
        List<PlanResult> plans = new ArrayList<>();
        for (Vehicle v : VV) plans.add(plan(v, VV, items));
        Collections.sort(plans, (a, b) -> {
            int k = Double.compare(a.cost, b.cost);
            return k != 0 ? k : a.loads.size() - b.loads.size();
        });
        R.plans = plans;
        R.best = plans.get(0);
        R.mix = mix(R.best, VV);
        LinkedHashSet<String> seen = new LinkedHashSet<>();
        for (PlanResult p : plans) {
            StringBuilder k = new StringBuilder();
            for (Mix x : mix(p, VV)) { if (k.length() > 0) k.append(" + "); k.append(x.n).append('×').append(x.v.name); }
            String key = k.toString();
            if (key.isEmpty() || seen.contains(key)) continue;
            seen.add(key);
            Alt a = new Alt(); a.key = key; a.p = p;
            R.alts.add(a);
        }
        if (R.withCost) {
            LinkedHashSet<Vehicle> used = new LinkedHashSet<>();
            for (Load b : R.best.loads) used.add(b.v);
            for (Vehicle v : used) if (!(vcost(v) > 0)) R.noCost.add(v);
        }
        R.groups = groupLoads(R.best.loads);
        for (int i : items) { R.totalKg += C.get(i).q * C.get(i).kg; R.totalPieces += (int) Math.round(C.get(i).q); }
        R.cost = planCost(R.best);
        return R;
    }

    /** Total pieces that would be planned (used to refuse very large lists). */
    public int pieceCount() {
        int n = 0;
        for (int i : usableItems()) n += (int) Math.round(C.get(i).q);
        return n;
    }

    /** For an item that fits no vehicle: the best vehicle where it would fit if inclined. */
    public InclineTip inclineTip(int i, List<Vehicle> VV) {
        Item it = C.get(i);
        InclineTip best = null;
        double l = it.l / 100, w = it.w / 100, h = it.h / 100;
        for (Vehicle v : VV) {
            if (it.kg > v.kg + E) continue;
            List<double[]> bases = new ArrayList<>();
            bases.add(new double[]{l, w, h});
            if (it.rot) bases.add(new double[]{w, l, h});
            for (double[] bd : bases) {
                int[] r = angRange(bd[0], bd[1], bd[2], v);
                if (r != null && (best == null || score(v) < score(best.v))) {
                    best = new InclineTip(); best.v = v; best.lo = r[0]; best.hi = r[1];
                }
            }
        }
        return best;
    }

    /** Suggest-angle advice for every vehicle in use. */
    public List<AngleAdvice> angleAdvice(int i, List<Vehicle> allVehicles) {
        Item it = C.get(i);
        double l = it.l / 100, w = it.w / 100, h = it.h / 100;
        List<AngleAdvice> out = new ArrayList<>();
        for (Vehicle v : usableVehicles(allVehicles)) {
            AngleAdvice a = new AngleAdvice();
            a.v = v;
            if (it.kg > v.kg + E) { a.tooHeavy = true; out.add(a); continue; }
            List<int[]> rs = new ArrayList<>();
            List<double[]> bases = new ArrayList<>();
            bases.add(new double[]{l, w, h});
            if (it.rot) bases.add(new double[]{w, l, h});
            for (double[] bd : bases) { int[] r = angRange(bd[0], bd[1], bd[2], v); if (r != null) rs.add(r); }
            a.fitsFlat = ((l <= v.L + E && w <= v.W + E) || (it.rot && w <= v.L + E && l <= v.W + E)) && h <= v.H + E;
            if (!rs.isEmpty()) {
                a.fitsInclined = true;
                a.lo = Integer.MAX_VALUE; a.hi = Integer.MIN_VALUE;
                for (int[] r : rs) { a.lo = Math.min(a.lo, r[0]); a.hi = Math.max(a.hi, r[1]); }
                a.suggested = Math.min(a.lo + 5, a.hi);
            }
            out.add(a);
        }
        return out;
    }
}
