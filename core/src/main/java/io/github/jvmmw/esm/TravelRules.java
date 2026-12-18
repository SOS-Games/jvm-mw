package io.github.jvmmw.esm;

/**
 * Travel pricing and travel time from TravelWindow. GMSTs are named
 * constants holding the vanilla Morrowind.esm values; a future GMST
 * parser replaces the constants behind these signatures. The merchant
 * barter offer is applied through {@link BarterRules#buyPrice} with
 * caller-supplied merchant terms, as OpenMW applies getBarterOffer.
 */
public final class TravelRules {
    /** GMST fMagesGuildTravel (travelwindow.cpp:61 @ f4bec41); read as int. */
    public static final int F_MAGES_GUILD_TRAVEL = 10;
    /** GMST fTravelMult (travelwindow.cpp:68 @ f4bec41), vanilla value. */
    public static final float F_TRAVEL_MULT = 4000f;
    /** GMST fTravelTimeMult (travelwindow.cpp:210 @ f4bec41), vanilla value. */
    public static final float F_TRAVEL_TIME_MULT = 16000f;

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
        int price;
        if (merchantInterior) {
            price = F_MAGES_GUILD_TRAVEL;
        } else {
            double distance = Math.sqrt(Math.pow(dx, 2) + Math.pow(dy, 2) + Math.pow(dz, 2));
            if (F_TRAVEL_MULT != 0f) {
                price = (int) (distance / F_TRAVEL_MULT);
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
        if (merchantInterior) {
            return 0;
        }
        float distance = (float) Math.sqrt(dx * dx + dy * dy);
        return (int) (distance / F_TRAVEL_TIME_MULT);
    }

    // travelwindow.cpp:89, 182-183 @ f4bec41: a destination is
    // enabled, and travel proceeds, when price does not exceed gold.
    public static boolean canAfford(int playerGold, int price) {
        return price <= playerGold;
    }
}
