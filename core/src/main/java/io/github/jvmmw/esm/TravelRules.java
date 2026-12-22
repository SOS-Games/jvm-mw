package io.github.jvmmw.esm;

/**
 * Travel pricing and travel time from TravelWindow. The three
 * GMST values are supplied live through {@link Gmsts} (vanilla
 * {@link Gmsts#VANILLA} backs the legacy constants path). The
 * merchant barter offer is applied through
 * {@link BarterRules#buyPrice} with caller-supplied merchant
 * terms, as OpenMW applies getBarterOffer.
 */
public final class TravelRules {
    /** GMST fMagesGuildTravel (travelwindow.cpp:61 @ f4bec41); read as int. */
    public static final int F_MAGES_GUILD_TRAVEL = 10;
    /** GMST fTravelMult (travelwindow.cpp:68 @ f4bec41), vanilla value. */
    public static final float F_TRAVEL_MULT = 4000f;
    /** GMST fTravelTimeMult (travelwindow.cpp:210 @ f4bec41), vanilla value. */
    public static final float F_TRAVEL_TIME_MULT = 16000f;

    /**
     * The three travel GMSTs (travelwindow.cpp:61, :68, :210
     * @ f4bec41), supplied live by the integrator. {@link #VANILLA}
     * carries the shipped Morrowind.esm values.
     */
    public record Gmsts(int magesGuildTravel, float travelMult, float travelTimeMult) {
        public static final Gmsts VANILLA =
            new Gmsts(F_MAGES_GUILD_TRAVEL, F_TRAVEL_MULT, F_TRAVEL_TIME_MULT);
    }

    private TravelRules() {
    }

    // travelwindow.cpp:49-82 @ f4bec41 (addDestination, price half).
    // The flat interior fare keys off the merchant's cell being
    // interior, not the destination. The exterior distance is 3D
    // (pos[2] included at :66-67), truncated to int, scaled by
    // 1 + followers, and floored at 1. The follower count is
    // supplied by the caller (OpenMW counts ActionTeleport followers
    // with the destination-interior flag at :77).
    public static int basePrice(boolean merchantInterior, double dx, double dy, double dz, int followers) {
        return basePrice(Gmsts.VANILLA, merchantInterior, dx, dy, dz, followers);
    }

    public static int basePrice(Gmsts gmsts, boolean merchantInterior,
                                double dx, double dy, double dz, int followers) {
        int price;
        if (merchantInterior) {
            price = gmsts.magesGuildTravel();
        } else {
            double distance = Math.sqrt(Math.pow(dx, 2) + Math.pow(dy, 2) + Math.pow(dz, 2));
            if (gmsts.travelMult() != 0f) {
                price = (int) (distance / gmsts.travelMult());
            } else {
                price = (int) distance;
            }
        }
        price *= 1 + followers;
        price = Math.max(1, price);
        return price;
    }

    // travelwindow.cpp:83 @ f4bec41: the destination price is the
    // merchant barter offer (buying branch) over the base price.
    public static int offerPrice(int basePrice, int playerMercantile, int sellerMercantile,
                                 int disposition, int playerLuck, int playerPersonality,
                                 int sellerLuck, int sellerPersonality,
                                 float playerFatigueTerm, float sellerFatigueTerm,
                                 boolean creatureMerchant) {
        return BarterRules.buyPrice(basePrice, playerMercantile, sellerMercantile, disposition,
            playerLuck, playerPersonality, sellerLuck, sellerPersonality,
            playerFatigueTerm, sellerFatigueTerm, creatureMerchant);
    }

    // travelwindow.cpp:203-214 @ f4bec41 (onTravelButtonClick): hours
    // from the 2D distance over fTravelTimeMult, truncated. Only an
    // exterior merchant cell charges travel time; interior travel
    // advances no clock.
    public static int travelHours(boolean merchantInterior, double dx, double dy) {
        return travelHours(Gmsts.VANILLA, merchantInterior, dx, dy);
    }

    public static int travelHours(Gmsts gmsts, boolean merchantInterior, double dx, double dy) {
        if (merchantInterior) {
            return 0;
        }
        float distance = (float) Math.sqrt(dx * dx + dy * dy);
        return (int) (distance / gmsts.travelTimeMult());
    }

    // travelwindow.cpp:134-155 + World::getCellName @ f4bec41:
    // interior destinations are labeled by cell name; exterior
    // cells by their NAME when set, else the region display name,
    // else the RGNN string, else the grid.
    public static String destinationLabel(String cellName, String exteriorName,
                                          String regionDisplayName, String regionName,
                                          int gridX, int gridY) {
        if (cellName != null && !cellName.isEmpty()) {
            return cellName;
        }
        if (exteriorName != null && !exteriorName.isEmpty()) {
            return exteriorName;
        }
        if (regionDisplayName != null && !regionDisplayName.isEmpty()) {
            return regionDisplayName;
        }
        if (regionName != null && !regionName.isEmpty()) {
            return regionName;
        }
        return gridX + "," + gridY;
    }

    // travelwindow.cpp:89, 182-183 @ f4bec41: a destination is
    // enabled, and travel proceeds, when price does not exceed gold.
    public static boolean canAfford(int playerGold, int price) {
        return price <= playerGold;
    }
}
