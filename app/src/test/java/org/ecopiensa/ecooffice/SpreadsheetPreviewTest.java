package org.ecopiensa.ecooffice;

import org.junit.Test;

public class SpreadsheetPreviewTest {
    @Test public void xlsxValuesAndOrder() throws Exception { SpreadsheetPreviewFixtures.xlsxValuesAndOrder(); }
    @Test public void odsValuesAndRepetitions() throws Exception { SpreadsheetPreviewFixtures.odsValuesAndRepetitions(); }
    @Test public void boundedPreviews() throws Exception { SpreadsheetPreviewFixtures.boundedPreviews(); }
    @Test public void rejectsUnsafeAndMalformed() throws Exception { SpreadsheetPreviewFixtures.rejectsUnsafeAndMalformed(); }
}
