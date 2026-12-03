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

    /** The bundled network, or empty if the game was built without one. */
    public static Optional<NeuralNetwork<?>> load() {
        try (InputStream in = BundledNetwork.class.getResourceAsStream(RESOURCE)) {
            if (in == null) {
                return Optional.empty();
            }
            return Optional.of(NeuralNetwork.load(in));
        } catch (IOException e) {
            throw new UncheckedIOException("could not read " + RESOURCE, e);
        }
    }
}
