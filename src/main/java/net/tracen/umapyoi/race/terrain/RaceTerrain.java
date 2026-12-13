package net.tracen.umapyoi.race.terrain;

/**
 * The race world's ground: how high it is at every column (pure; no Minecraft). Rolling hills everywhere, from
 * {@link #BASE} (where the racecourses are built: their builders level their own area and blend its edge into the
 * hills) up to {@link #HEIGHT} above it, low enough to keep the view from the stand and the painted backdrop beyond.
 * Only ever at or above the base for now (room is left below it for water later). Seeded from the world.
 */
public final class RaceTerrain {
    /** The lowest the ground goes (the grass block's height); courses are built at it. */
    public static final int BASE = 64;
    /** The highest the hills go above the base. */
    static final double HEIGHT = 16;

    private final Noise big, middle, small;

    public RaceTerrain(long seed) {
        this.big = new Noise(seed ^ 0x52414345L);
        this.middle = new Noise(seed * 31 + 0x48494C4CL);
        this.small = new Noise(seed * 961 + 0x5345454FL);
    }

    /** The height of the ground's top block at this column. */
    public int height(int x, int z) {
        return BASE + (int) Math.round(rise(x + 0.5, z + 0.5));
    }

    private static final Noise WOBBLE = new Noise(0x534B495254L);

    /** A slow wobble, about -1 to 1, the same in every world: for edges that shouldn't run straight. */
    public static double wobble(double x, double z) {
        return Math.max(-1, Math.min(1, 1.5 * WOBBLE.at(x / 60, z / 60)));
    }

    /** Blocks above the base at this place. */
    double rise(double x, double z) {
        double n = 0.6 * big.at(x / 220, z / 220) + 0.3 * middle.at(x / 90, z / 90) + 0.1 * small.at(x / 35, z / 35);
        return HEIGHT * Math.max(0, Math.min(1, 0.15 + 1.5 * n));
    }

    /** Smooth 2D gradient noise (Perlin's), about -1 to 1, from a seed. */
    static final class Noise {
        private final int[] perm = new int[512];

        Noise(long seed) {
            int[] p = new int[256];
            for (int i = 0; i < 256; i++)
                p[i] = i;
            long s = seed;
            for (int i = 255; i > 0; i--) {
                s = s * 6364136223846793005L + 1442695040888963407L;
                int j = (int) Long.remainderUnsigned(s >>> 16, i + 1);
                int t = p[i];
                p[i] = p[j];
                p[j] = t;
            }
            for (int i = 0; i < 512; i++)
                perm[i] = p[i & 255];
        }

        double at(double x, double z) {
            int xi = (int) Math.floor(x), zi = (int) Math.floor(z);
            double xf = x - xi, zf = z - zi;
            int a = xi & 255, b = zi & 255;
            double u = fade(xf), v = fade(zf);
            double n00 = grad(perm[perm[a] + b], xf, zf), n10 = grad(perm[perm[a + 1] + b], xf - 1, zf);
            double n01 = grad(perm[perm[a] + b + 1], xf, zf - 1), n11 = grad(perm[perm[a + 1] + b + 1], xf - 1, zf - 1);
            double nx0 = n00 + u * (n10 - n00), nx1 = n01 + u * (n11 - n01);
            return (nx0 + v * (nx1 - nx0)) * 1.4142;
        }

        private static double fade(double t) {
            return t * t * t * (t * (t * 6 - 15) + 10);
        }

        private static double grad(int hash, double x, double z) {
            return switch (hash & 7) {
                case 0 -> x + z;
                case 1 -> -x + z;
                case 2 -> x - z;
                case 3 -> -x - z;
                case 4 -> x;
                case 5 -> -x;
                case 6 -> z;
                default -> -z;
            } * 0.7071;
        }
    }
}
