package org.ecopiensa.ecooffice;
import org.junit.Test;
public class OdsEditorTest {
    @Test public void copiesOnly() throws Exception { OdsEditorFixtures.copiesOnly(); }
    @Test public void protectsCellsAndPackages() throws Exception { OdsEditorFixtures.protectsCellsAndPackages(); }
}
