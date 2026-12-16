package so.alaz.glintwork.hook;

import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.mockito.Mockito;

/**
 * Clears every inline mock after each test. The mock maker holds the state of an inline mock strongly, and the
 * stubs and recorded calls of the mocks of a {@link Rig} reach the mocks again through the rig, so without this
 * every rig of a run stays in memory.
 */
final class InlineMocks implements AfterEachCallback {

    @Override
    public void afterEach(ExtensionContext context) {
        Mockito.framework().clearInlineMocks();
    }
}
