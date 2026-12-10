import java.util.Random;
import java.util.function.Consumer;

public class VerificationRunner {
    static final double TMOD = 20000, WARMUP = 1000;
    static final int RUNS = 20;

    static void experiment(String label, Consumer<QuarryParams> change) throws Exception {
        QuarryParams p = new QuarryParams();
        change.accept(p);
        double[] m = QuarryModel.replicate(p, TMOD, WARMUP, RUNS)[0];
        StringBuilder sb = new StringBuilder(label);
        for (double v : m) sb.append(String.format(";%.3f", v));
        System.out.println(sb);
    }

    public static void main(String[] args) throws Exception {
        System.out.println("Експеримент;" + String.join(";", QuarryResult.names(3)));
        experiment("1 базовий", p -> { });
        experiment("2 вантаження 20 т: 8", p -> p.loadMean[0] = 8);
        experiment("3 вантаження 50 т: 15", p -> p.loadMean[1] = 15);
        experiment("4 вантаження: 3 і 6", p -> { p.loadMean[0] = 3; p.loadMean[1] = 6; });
        experiment("5 розвантаження 20 т: 8", p -> p.unloadMean[0] = 8);
        experiment("6 розвантаження 50 т: 6", p -> p.unloadMean[1] = 6);
        experiment("7 розвантаження: 3 і 2", p -> { p.unloadMean[0] = 3; p.unloadMean[1] = 2; });
        experiment("8 переїзд: 4 і 5", p -> { p.goTime[0] = 4; p.goTime[1] = 5; });
        experiment("9 повернення: 3 і 3,5", p -> { p.backTime[0] = 3; p.backTime[1] = 3.5; });

        for (int t = 0; t < 2; t++) {
            QuarryParams p = new QuarryParams();
            p.excavators = 1;
            p.trucksPerType = t == 0 ? new int[]{1, 0} : new int[]{0, 1};
            double[] m = QuarryModel.replicate(p, TMOD, WARMUP, RUNS)[0];
            double cycle = p.loadMean[t] + p.goTime[t] + p.unloadMean[t] + p.backTime[t];
            System.out.printf("Одна вантажівка %d т: модель N_E=%.3f U_E=%.3f N_D=%.3f U_D=%.3f; аналітично U_E=%.3f U_D=%.3f%n",
                    p.capacity[t], m[0], m[2], m[1], m[3], p.loadMean[t] / cycle, p.unloadMean[t] / cycle);
        }

        double[][] own = new double[RUNS][], lib = new double[RUNS][], ev = new double[RUNS][];
        Random rnd = new Random(1);
        for (int r = 0; r < RUNS; r++) {
            own[r] = QuarryModel.run(new QuarryParams(), TMOD, WARMUP, TMOD).values();
            lib[r] = QuarryModel.runLibrary(new QuarryParams(), TMOD, WARMUP).values();
            ev[r] = EventQuarrySim.run(new QuarryParams(), TMOD, WARMUP, rnd).values();
        }
        String[] lbl = {"Власний алгоритм", "Бібліотека PetriObjModelPaint", "Подійна модель (FIFO)"};
        double[][][] all = {own, lib, ev};
        for (int a = 0; a < 3; a++) {
            double[][] ms = QuarryModel.meanAndSd(all[a]);
            StringBuilder sb = new StringBuilder(lbl[a]);
            for (int j = 0; j < ms[0].length; j++) sb.append(String.format(";%.3f", ms[0][j]));
            System.out.println(sb);
        }
    }
}
