package org.ecopiensa.ecooffice;
import org.junit.Test;
public class XlsxEditorTest {
    @Test public void copiesOnly() throws Exception { XlsxEditorFixtures.copiesOnly(); }
    @Test public void rejectsUnsafe() throws Exception { XlsxEditorFixtures.rejectsUnsafe(); }
    @Test public void snapshotDigest() throws Exception { XlsxEditorFixtures.snapshotDigest(); }
}
