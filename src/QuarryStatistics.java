import java.util.ArrayList;
import java.util.List;
import ua.stetsenkoinna.petriobj.*;

public class QuarryStatistics implements SimulationStatisticCollector {
    private final QuarryParams p;
    private final double warmup, tmod, sampleStep;

    private double tPrev = 0;
    private double[] state;
    private final double[] area;
    private final int[][] unloads;
    private double nextSample;
    private final List<double[]> series = new ArrayList<>();

    private final int nE, iTruckCr, iBusyCr, iBusyE;

    public QuarryStatistics(QuarryParams p, double warmup, double tmod, double sampleStep) {
        this.p = p; this.warmup = warmup; this.tmod = tmod; this.sampleStep = sampleStep;
        nE = p.excavators;
        iTruckCr = nE; iBusyE = nE + 1; iBusyCr = 2 * nE + 1;
        area = new double[2 * nE + 2];
        unloads = new int[nE + 1][2];
        nextSample = warmup + sampleStep;
    }

    private double[] observe(PetriNet net) {
        double[] s = new double[area.length];
        for (int i = 1; i <= nE; i++) {
            for (int t = 0; t < 2; t++) {
                int k = QuarryNet.TYPES[t];
                s[i - 1] += mark(net, QuarryNet.atExcavator(i, k)) + buffer(net, QuarryNet.loading(i, k));
                s[iTruckCr] += mark(net, QuarryNet.atCrusher(i, k)) + buffer(net, QuarryNet.unloading(i, k));
            }
            s[iBusyE + i - 1] = 1 - mark(net, QuarryNet.excavatorFree(i));
        }
        s[iBusyCr] = 1 - mark(net, QuarryNet.CRUSHER_FREE);
        return s;
    }

    private static int mark(PetriNet net, String name) { return net.getListP()[net.strToNumP(name)].getMark(); }
    private static int buffer(PetriNet net, String name) { return net.getListT()[net.strToNumT(name)].getBuffer(); }

    private void accumulate(double t) {
        double end = Math.min(t, tmod);
        if (state != null) {
            while (nextSample <= end) {
                double from = Math.max(tPrev, warmup);
                double[] row = new double[area.length + 1];
                row[0] = nextSample;
                for (int j = 0; j < area.length; j++) {
                    double part = nextSample > from ? state[j] * (nextSample - from) : 0;
                    row[j + 1] = (area[j] + part) / (nextSample - warmup);
                }
                series.add(row);
                nextSample += sampleStep;
            }
            double from = Math.max(tPrev, warmup);
            if (end > from) {
                for (int j = 0; j < area.length; j++) area[j] += state[j] * (end - from);
            }
        }
        tPrev = t;
    }

    @Override public boolean shouldCollect(double currentTime) { return true; }

    @Override public void onTimeStep(double currentTime, PetriNet net, int petriObjId) {
        accumulate(currentTime);
        state = observe(net);
    }

    @Override public void flush(double currentTime) { }

    @Override public void onFiringPhase(double time, FiringPhase phase, PetriT tr, Iterable<PetriSim> objects) {
        if (phase == FiringPhase.AFTER_ACT_OUT && time >= warmup && tr.getName().startsWith("Розвантаження")) {
            String n = tr.getName();
            int i = Integer.parseInt(n.substring("Розвантаження ".length(), n.indexOf(' ', "Розвантаження ".length())));
            unloads[i][n.contains("(20 т)") ? 0 : 1]++;
        }
    }

    @Override public void onSimulationEnd(double end, Iterable<PetriSim> objects) { accumulate(tmod); }

    @Override public void shutdown() { }

    public QuarryResult result() {
        double len = tmod - warmup;
        QuarryResult r = new QuarryResult(nE);
        for (int i = 0; i < nE; i++) {
            r.meanTrucksExc[i] = area[i] / len;
            r.loadExc[i] = area[iBusyE + i] / len;
        }
        r.meanTrucksCrusher = area[iTruckCr] / len;
        r.loadCrusher = area[iBusyCr] / len;
        double tons = 0;
        for (int i = 1; i <= nE; i++) for (int t = 0; t < 2; t++) tons += unloads[i][t] * p.capacity[t];
        r.throughput = tons / len * 60.0;
        r.series = series;
        return r;
    }
}
