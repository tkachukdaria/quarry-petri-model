import java.util.ArrayList;
import ua.stetsenkoinna.petriobj.*;

public class QuarryNet {
    public static final int[] TYPES = {20, 50};

    public static String atExcavator(int i, int k)  { return "Біля екскаватора " + i + " (" + k + " т)"; }
    public static String loaded(int i, int k)       { return "Завантажена " + i + " (" + k + " т)"; }
    public static String atCrusher(int i, int k)    { return "Біля дробівки " + i + " (" + k + " т)"; }
    public static String unloaded(int i, int k)     { return "Розвантажена " + i + " (" + k + " т)"; }
    public static String excavatorFree(int i)       { return "Екскаватор " + i + " вільний"; }
    public static final String CRUSHER_FREE = "Дробівка вільна";
    public static String loading(int i, int k)      { return "Вантаження " + i + " (" + k + " т)"; }
    public static String travel(int i, int k)       { return "Переїзд " + i + " (" + k + " т)"; }
    public static String unloading(int i, int k)    { return "Розвантаження " + i + " (" + k + " т)"; }
    public static String back(int i, int k)         { return "Повернення " + i + " (" + k + " т)"; }

    public static PetriNet create(QuarryParams p) throws ExceptionInvalidTimeDelay {
        ArrayList<PetriP> places = new ArrayList<>();
        ArrayList<PetriT> trans = new ArrayList<>();
        ArrayList<ArcIn> in = new ArrayList<>();
        ArrayList<ArcOut> out = new ArrayList<>();

        PetriP crusherFree = new PetriP(CRUSHER_FREE, p.crushers);
        places.add(crusherFree);

        for (int i = 1; i <= p.excavators; i++) {
            PetriP excFree = new PetriP(excavatorFree(i), 1);
            places.add(excFree);
            for (int t = 0; t < TYPES.length; t++) {
                int k = TYPES[t];
                PetriP qExc = new PetriP(atExcavator(i, k), p.trucksPerType[t]);
                PetriP pLoaded = new PetriP(loaded(i, k), 0);
                PetriP qCr = new PetriP(atCrusher(i, k), 0);
                PetriP pEmpty = new PetriP(unloaded(i, k), 0);
                places.add(qExc); places.add(pLoaded); places.add(qCr); places.add(pEmpty);

                PetriT tLoad = new PetriT(loading(i, k), p.loadMean[t]);
                tLoad.setDistribution("exp", p.loadMean[t]);
                PetriT tGo = new PetriT(travel(i, k), p.goTime[t]);
                PetriT tUnload = new PetriT(unloading(i, k), p.unloadMean[t]);
                tUnload.setDistribution("exp", p.unloadMean[t]);
                tUnload.setPriority(p.unloadPriority[t]);
                PetriT tBack = new PetriT(back(i, k), p.backTime[t]);
                trans.add(tLoad); trans.add(tGo); trans.add(tUnload); trans.add(tBack);

                in.add(new ArcIn(qExc, tLoad, 1));
                in.add(new ArcIn(excFree, tLoad, 1));
                out.add(new ArcOut(tLoad, excFree, 1));
                out.add(new ArcOut(tLoad, pLoaded, 1));

                in.add(new ArcIn(pLoaded, tGo, 1));
                out.add(new ArcOut(tGo, qCr, 1));

                in.add(new ArcIn(qCr, tUnload, 1));
                in.add(new ArcIn(crusherFree, tUnload, 1));
                out.add(new ArcOut(tUnload, crusherFree, 1));
                out.add(new ArcOut(tUnload, pEmpty, 1));

                in.add(new ArcIn(pEmpty, tBack, 1));
                out.add(new ArcOut(tBack, qExc, 1));
            }
        }
        PetriNet net = new PetriNet("Quarry", places, trans, in, out);
        PetriP.initNext();
        PetriT.initNext();
        ArcIn.initNext();
        ArcOut.initNext();
        return net;
    }
}
