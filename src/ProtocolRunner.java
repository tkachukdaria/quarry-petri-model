import java.util.Random;

public class ProtocolRunner {
    public static void main(String[] args) throws Exception {
        double until = args.length > 0 ? Double.parseDouble(args[0]) : 20;
        QuarryParams p = new QuarryParams();
        QuarrySimulator sim = new QuarrySimulator(QuarryNet.create(p), p, new Random(7));
        StringBuilder sb = new StringBuilder();
        sim.setProtocol(sb, until);
        sim.go(until, 0, until);
        System.out.print(sb);
    }
}
