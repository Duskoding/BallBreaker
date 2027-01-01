package duskis.ai;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Optional;
import org.neuroph.core.NeuralNetwork;

/** The trained network that ships inside the game (src/main/resources/best.nnet). */
public final class BundledNetwork {
    public static final String RESOURCE = "/best.nnet";

    private BundledNetwork() {
    }

    /** The network from before aim training (6 inputs, no target), kept to compare against. */
    public static final String BEFORE_AIMING = "/before-aiming.nnet";

    /**
     * The best network using only the original 6 inputs: 15 generations of catch drills, then 15
     * of normal games under the original fitness ({@code drillGens=15 drills=40 seed=99}).
     */
    public static final String SIX_INPUT = "/six-input.nnet";

    /**
     * The teacher's 3-input network: ball x, paddle x, and the angle from the paddle to the target
     * brick. Trained by evolution only (no player to copy, nothing calculated beyond that one angle).
     */
    public static final String THREE_INPUT = "/three-input.nnet";

    /** The bundled network, or empty if the game was built without one. */
    public static Optional<NeuralNetwork<?>> load() {
        return load(RESOURCE);
    }

    /** A network bundled under {@code resource} (e.g. {@link #BEFORE_AIMING}), or empty if there isn't one. */
    public static Optional<NeuralNetwork<?>> load(String resource) {
        try (InputStream in = BundledNetwork.class.getResourceAsStream(resource)) {
            if (in == null) {
                return Optional.empty();
            }
            return Optional.of(NeuralNetwork.load(in));
        } catch (IOException e) {
            throw new UncheckedIOException("could not read " + resource, e);
        }
    }
}
