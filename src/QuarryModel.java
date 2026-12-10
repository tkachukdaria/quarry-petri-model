import java.util.ArrayList;
import java.util.Random;
import ua.stetsenkoinna.petriobj.*;

public class QuarryModel {
    private static final Random RND = new Random(2026);

    public static QuarryResult run(QuarryParams p, double tmod, double warmup, double sampleStep) throws Exception {
        PetriNet net = QuarryNet.create(p);
        QuarrySimulator sim = new QuarrySimulator(net, p, RND);
        return sim.go(tmod, warmup, sampleStep);
    }

    public static QuarryResult runLibrary(QuarryParams p, double tmod, double warmup) throws Exception {
        PetriNet net = QuarryNet.create(p);
        ArrayList<PetriSim> list = new ArrayList<>();
        list.add(new PetriSim(net));
        PetriObjModel model = new PetriObjModel(list);
        model.setIsProtokol(false);
        QuarryStatistics stats = new QuarryStatistics(p, warmup, tmod, tmod);
        model.setStatisticCollector(stats);
        model.go(tmod);
        return stats.result();
    }

    public static double[][] replicate(QuarryParams p, double tmod, double warmup, int n) throws Exception {
        double[][] v = new double[n][];
        for (int r = 0; r < n; r++) v[r] = run(p, tmod, warmup, tmod).values();
        return meanAndSd(v);
    }

    public static double[][] meanAndSd(double[][] v) {
        int n = v.length, m = v[0].length;
        double[] mean = new double[m], sd = new double[m];
        for (double[] row : v) for (int j = 0; j < m; j++) mean[j] += row[j] / n;
        for (double[] row : v) for (int j = 0; j < m; j++) sd[j] += (row[j] - mean[j]) * (row[j] - mean[j]);
        for (int j = 0; j < m; j++) sd[j] = n > 1 ? Math.sqrt(sd[j] / (n - 1)) : 0;
        return new double[][]{mean, sd};
    }

    public static void main(String[] args) throws Exception {
        double tmod = args.length > 0 ? Double.parseDouble(args[0]) : 10000;
        QuarryResult r = run(new QuarryParams(), tmod, 0, tmod);
        String[] names = QuarryResult.names(3);
        double[] v = r.values();
        System.out.println("Час моделювання: " + tmod + " хв");
        for (int j = 0; j < v.length; j++) System.out.printf("%-18s %.4f%n", names[j], v[j]);
    }
}
