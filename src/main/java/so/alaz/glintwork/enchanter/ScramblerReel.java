package so.alaz.glintwork.enchanter;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;
import so.alaz.glintwork.definition.Category;
import so.alaz.glintwork.definition.IntRange;
import so.alaz.glintwork.item.Book;

/**
 * The frames of the animation that follows a scrambler: books to show one after the other, the last of which is
 * the book the scrambler made. A reel is data to show and holds no item.
 *
 * @param frames the books to show, in order, at least one
 * @param shown the index of the frame on show
 */
public record ScramblerReel(List<Book> frames, int shown) {

    /** The ticks between two frames. */
    public static final int PERIOD_TICKS = 2;

    /**
     * Copies the frames and checks the index.
     *
     * @throws IllegalArgumentException when there is no frame or the index is not one of a frame
     */
    public ScramblerReel {
        frames = List.copyOf(frames);
        if (frames.isEmpty() || shown < 0 || shown >= frames.size()) {
            throw new IllegalArgumentException("A reel shows one of its frames, and has one at least.");
        }
    }

    /**
     * The reel of an animation of {@code ticks} that lands on {@code result}: one frame for each
     * {@link #PERIOD_TICKS} ticks, then {@code result}. Each frame before it is a book of the enchantment and level
     * of {@code result}, with a success percent and then a destroy percent drawn from the ranges of
     * {@code category}. The reel starts at its first frame.
     *
     * @param ticks the length of the animation, 0 or more
     */
    public static ScramblerReel of(Book result, Category category, int ticks, RandomGenerator random) {
        List<Book> frames = new ArrayList<>();
        for (int frame = 0; frame < Math.max(0, ticks) / PERIOD_TICKS; frame++) {
            frames.add(new Book(result.enchantment(), result.level(), within(category.success(), random),
                within(category.destroy(), random)));
        }
        frames.add(result);
        return new ScramblerReel(frames, 0);
    }

    private static int within(IntRange range, RandomGenerator random) {
        return range.min() + random.nextInt(range.max() - range.min() + 1);
    }

    /** The book on show. */
    public Book current() {
        return frames.get(shown);
    }

    /** The book the reel lands on, which the scrambler made. */
    public Book result() {
        return frames.getLast();
    }

    /** Whether the frame on show is the last one. */
    public boolean last() {
        return shown == frames.size() - 1;
    }

    /** The reel at its next frame, or this reel at its last one. */
    public ScramblerReel next() {
        return last() ? this : new ScramblerReel(frames, shown + 1);
    }
}
