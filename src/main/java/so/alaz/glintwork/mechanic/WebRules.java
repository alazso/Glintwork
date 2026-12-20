package so.alaz.glintwork.mechanic;

import java.util.Set;
import org.bukkit.block.BlockFace;
import org.jetbrains.annotations.Nullable;

/**
 * Where a web of Sticky-Shot may go. A web sends its neighbours updates when it is placed and when it is removed, and
 * counts as a solid block to them while it stands, so the rules keep it away from the blocks that change from that: it
 * goes only into air or into a plant or a snow layer it puts back, never above farmland or a dirt path, beside a
 * cactus, a chorus plant or a chorus flower, in front of an observer or beside a piston, a piston head, a moving
 * piston, a sticky piston, a dispenser or a dropper.
 */
public final class WebRules {

    /** The blocks below a spot that turn to dirt under a web. */
    static final Set<String> SOILS = Set.of("farmland", "dirt_path");
    /** The blocks on any face of a spot that may break when a web stands there in place of air. */
    static final Set<String> CHORUS = Set.of("chorus_plant", "chorus_flower");
    /**
     * The blocks beside a spot that a neighbour update of a web, placed or removed, may fire. A piston head passes an
     * update on to its piston, and a moving piston is part of a piston in motion.
     */
    static final Set<String> FIRED = Set.of("piston", "sticky_piston", "piston_head", "moving_piston", "dispenser",
        "dropper");

    private static final String OUTSIDE = "void_air";

    private WebRules() {
    }

    /**
     * The answer for one spot.
     *
     * @param replaced what the web replaces and puts back, {@code null} when no web may go there
     * @param reason why no web may go there, as a clause that fits after a colon; empty when one may
     */
    public record Verdict(WebLedger.@Nullable Replaced replaced, String reason) {

        /** A web may go there in place of {@code replaced}. */
        static Verdict allow(WebLedger.Replaced replaced) {
            return new Verdict(replaced, "");
        }

        /** No web may go there, for {@code reason}. */
        static Verdict refuse(String reason) {
            return new Verdict(null, reason);
        }

        /** Whether a web may go there. */
        public boolean allowed() {
            return replaced != null;
        }
    }

    /**
     * Whether a web may go at the spot of {@code view}, checked in order: the block at the spot, every block beside
     * it read, the block below, a cactus on the four sides, a chorus plant or chorus flower on the six faces, an
     * observer that watches the spot, and a piston, piston head, moving piston, sticky piston, dispenser or dropper on
     * the six faces.
     */
    public static Verdict judge(WebView view) {
        WebView.Cell here = view.here();
        if (!here.read()) {
            return Verdict.refuse(unread());
        }
        if (OUTSIDE.equals(here.type())) {
            return Verdict.refuse("the spot is outside the build height");
        }
        WebLedger.Replaced replaced = WebLedger.Replaced.of(here.type(), here.layers());
        if (replaced == null) {
            return Verdict.refuse("the spot holds " + here.type() + (here.layers() > 1 ? " of " + here.layers()
                + " layers" : "") + ", which a web never replaces");
        }
        for (BlockFace face : WebView.FACES) {
            if (!view.at(face).read()) {
                return Verdict.refuse(unread());
            }
        }
        String below = view.at(BlockFace.DOWN).type();
        if (SOILS.contains(below)) {
            return Verdict.refuse("the block below is " + below + ", which turns to dirt under a web");
        }
        for (BlockFace side : WebView.SIDES) {
            if ("cactus".equals(view.at(side).type())) {
                return Verdict.refuse("a cactus beside the spot would break");
            }
        }
        for (BlockFace face : WebView.FACES) {
            String type = view.at(face).type();
            if (CHORUS.contains(type)) {
                return Verdict.refuse("a " + type + " beside the spot could break");
            }
        }
        for (BlockFace face : WebView.FACES) {
            WebView.Cell cell = view.at(face);
            if ("observer".equals(cell.type()) && cell.facing() == face.getOppositeFace()) {
                return Verdict.refuse("an observer watches the spot");
            }
        }
        for (BlockFace face : WebView.FACES) {
            String type = view.at(face).type();
            if (FIRED.contains(type)) {
                return Verdict.refuse("a " + type + " beside the spot could fire");
            }
        }
        return Verdict.allow(replaced);
    }

    private static String unread() {
        return "the spot or a block beside it is in a chunk that is not loaded or that another thread runs";
    }
}
