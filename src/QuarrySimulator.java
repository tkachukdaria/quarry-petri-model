import java.util.*;
import ua.stetsenkoinna.petriobj.*;

public class QuarrySimulator {
    private static final double INF = Double.MAX_VALUE;

    private final QuarryParams p;
    private final PetriT[] trans;
    private final String[] placeName;
    private final int[] mark;
    private final int[][] inP, inW, outP, outW;
    private final double[] tOut;
    private final Random rnd;
    private double t = 0;

    private final int[][] excPlaces, excTrans;
    private final int[] crPlaces, crTrans, excFree;
    private final int crFree;
    private final int[] unloadType;

    private final double[] area;
    private double[] state;
    private double tPrev = 0;
    private double tons = 0;
    private double warmup, tmod, sampleStep, nextSample;
    private final List<double[]> series = new ArrayList<>();
    private StringBuilder protocol;
    private double protocolUntil;

    public QuarrySimulator(PetriNet net, QuarryParams p, Random rnd) {
        this.p = p;
        this.rnd = rnd;
        PetriP[] pl = net.getListP();
        trans = net.getListT();
        int np = pl.length, nt = trans.length;
        placeName = new String[np];
        mark = new int[np];
        Map<String, Integer> pIdx = new HashMap<>(), tIdx = new HashMap<>();
        for (int j = 0; j < np; j++) { placeName[j] = pl[j].getName(); mark[j] = pl[j].getMark(); pIdx.put(placeName[j], j); }
        for (int j = 0; j < nt; j++) tIdx.put(trans[j].getName(), j);

        List<List<int[]>> ins = new ArrayList<>(), outs = new ArrayList<>();
        for (int j = 0; j < nt; j++) { ins.add(new ArrayList<>()); outs.add(new ArrayList<>()); }
        for (ArcIn a : net.getArcIn()) ins.get(tIdx.get(a.getNameT())).add(new int[]{pIdx.get(a.getNameP()), a.getQuantity()});
        for (ArcOut a : net.getArcOut()) outs.get(tIdx.get(a.getNameT())).add(new int[]{pIdx.get(a.getNameP()), a.getQuantity()});
        inP = new int[nt][]; inW = new int[nt][]; outP = new int[nt][]; outW = new int[nt][];
        for (int j = 0; j < nt; j++) {
            inP[j] = ins.get(j).stream().mapToInt(x -> x[0]).toArray();
            inW[j] = ins.get(j).stream().mapToInt(x -> x[1]).toArray();
            outP[j] = outs.get(j).stream().mapToInt(x -> x[0]).toArray();
            outW[j] = outs.get(j).stream().mapToInt(x -> x[1]).toArray();
        }
        tOut = new double[nt];
        Arrays.fill(tOut, INF);

        int n = p.excavators;
        excPlaces = new int[n][2];
        excTrans = new int[n][2];
        crPlaces = new int[2 * n];
        crTrans = new int[2 * n];
        excFree = new int[n];
        unloadType = new int[nt];
        Arrays.fill(unloadType, -1);
        for (int i = 1; i <= n; i++) {
            excFree[i - 1] = pIdx.get(QuarryNet.excavatorFree(i));
            for (int k = 0; k < 2; k++) {
                int cap = QuarryNet.TYPES[k];
                excPlaces[i - 1][k] = pIdx.get(QuarryNet.atExcavator(i, cap));
                excTrans[i - 1][k] = tIdx.get(QuarryNet.loading(i, cap));
                crPlaces[2 * (i - 1) + k] = pIdx.get(QuarryNet.atCrusher(i, cap));
                crTrans[2 * (i - 1) + k] = tIdx.get(QuarryNet.unloading(i, cap));
                unloadType[crTrans[2 * (i - 1) + k]] = k;
            }
        }
        crFree = pIdx.get(QuarryNet.CRUSHER_FREE);
        area = new double[2 * n + 2];
    }

    public void setProtocol(StringBuilder sb, double until) {
        protocol = sb;
        protocolUntil = until;
    }

    public QuarryResult go(double tmod, double warmup, double sampleStep) {
        this.tmod = tmod;
        this.warmup = warmup;
        this.sampleStep = sampleStep;
        nextSample = warmup + sampleStep;
        input();
        while (t < tmod) {
            double tMin = INF;
            for (double x : tOut) tMin = Math.min(tMin, x);
            if (tMin == INF) break;
            accumulate(tMin);
            t = tMin;
            if (t > tmod) break;
            output();
            input();
        }
        accumulate(tmod);
        return result();
    }

    private boolean enabled(int j) {
        if (tOut[j] != INF) return false;
        for (int a = 0; a < inP[j].length; a++)
            if (mark[inP[j][a]] < inW[j][a]) return false;
        return true;
    }

    private void input() {
        List<Integer> active = new ArrayList<>();
        while (true) {
            active.clear();
            for (int j = 0; j < trans.length; j++) if (enabled(j)) active.add(j);
            if (active.isEmpty()) break;
            int j = resolveConflict(active);
            for (int a = 0; a < inP[j].length; a++) mark[inP[j][a]] -= inW[j][a];
            tOut[j] = t + delay(trans[j]);
            log("вхід", j);
        }
    }

    private void output() {
        List<Integer> order = new ArrayList<>();
        for (int j = 0; j < trans.length; j++) if (tOut[j] == t) order.add(j);
        Collections.shuffle(order, rnd);
        for (int j : order) {
            for (int a = 0; a < outP[j].length; a++) mark[outP[j][a]] += outW[j][a];
            tOut[j] = INF;
            if (unloadType[j] >= 0 && t >= warmup) tons += p.capacity[unloadType[j]];
            log("вихід", j);
        }
    }

    private int resolveConflict(List<Integer> active) {
        int best = Integer.MIN_VALUE;
        for (int j : active) best = Math.max(best, trans[j].getPriority());
        List<Integer> top = new ArrayList<>();
        double sum = 0;
        for (int j : active) if (trans[j].getPriority() == best) { top.add(j); sum += trans[j].getProbability(); }
        double r = rnd.nextDouble() * sum;
        for (int j : top) {
            r -= trans[j].getProbability();
            if (r < 0) return j;
        }
        return top.get(top.size() - 1);
    }

    private double delay(PetriT tr) {
        double d = tr.getParameter();
        if ("exp".equalsIgnoreCase(tr.getDistribution())) return -d * Math.log(1 - rnd.nextDouble());
        return d;
    }

    private double[] observe() {
        int n = p.excavators;
        double[] s = new double[area.length];
        for (int i = 0; i < n; i++) {
            for (int k = 0; k < 2; k++) {
                s[i] += mark[excPlaces[i][k]] + (tOut[excTrans[i][k]] != INF ? 1 : 0);
                s[n] += mark[crPlaces[2 * i + k]] + (tOut[crTrans[2 * i + k]] != INF ? 1 : 0);
            }
            s[n + 1 + i] = 1 - mark[excFree[i]];
        }
        s[2 * n + 1] = (double) (p.crushers - mark[crFree]) / p.crushers;
        return s;
    }

    private void accumulate(double tNext) {
        if (state == null) state = observe();
        double end = Math.min(tNext, tmod);
        double from = Math.max(tPrev, warmup);
        while (nextSample <= end) {
            double[] row = new double[area.length + 1];
            row[0] = nextSample;
            for (int j = 0; j < area.length; j++) {
                double part = nextSample > from ? state[j] * (nextSample - from) : 0;
                row[j + 1] = (area[j] + part) / (nextSample - warmup);
            }
            series.add(row);
            nextSample += sampleStep;
        }
        if (end > from)
            for (int j = 0; j < area.length; j++) area[j] += state[j] * (end - from);
        tPrev = tNext;
        state = null;
    }

    private void log(String what, int j) {
        if (protocol == null || t > protocolUntil) return;
        StringBuilder m = new StringBuilder();
        int[] ps = what.equals("вхід") ? inP[j] : outP[j];
        for (int x : ps) m.append(placeName[x]).append('=').append(mark[x]).append("; ");
        protocol.append(String.format(Locale.US, "t=%8.3f  %-5s %-24s %s%s%n", t, what, "«" + trans[j].getName() + "»",
                what.equals("вхід") ? String.format(Locale.US, "вихід о t=%.3f; ", tOut[j]) : "", m));
    }

    private QuarryResult result() {
        int n = p.excavators;
        double len = tmod - warmup;
        QuarryResult r = new QuarryResult(n);
        for (int i = 0; i < n; i++) {
            r.meanTrucksExc[i] = area[i] / len;
            r.loadExc[i] = area[n + 1 + i] / len;
        }
        r.meanTrucksCrusher = area[n] / len;
        r.loadCrusher = area[2 * n + 1] / len;
        r.throughput = tons / len * 60.0;
        r.series = series;
        return r;
    }
}
