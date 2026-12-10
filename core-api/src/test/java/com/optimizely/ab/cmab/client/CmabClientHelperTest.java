/**
 * Copyright 2026, Optimizely
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.optimizely.ab.cmab.client;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class CmabClientHelperTest {

    private static final String US_ENDPOINT = "https://prediction.cmab.optimizely.com/predict/%s";
    private static final String EU_ENDPOINT = "https://eu.prediction.cmab.optimizely.com/predict/%s";

    @Test
    public void endpointConstantsAreUnchanged() {
        assertEquals(US_ENDPOINT, CmabClientHelper.CMAB_PREDICTION_ENDPOINT);
        assertEquals(EU_ENDPOINT, CmabClientHelper.CMAB_EU_PREDICTION_ENDPOINT);
        assertEquals("US", CmabClientHelper.DEFAULT_CMAB_REGION);
        assertEquals("EU", CmabClientHelper.EU_CMAB_REGION);
    }

    @Test
    public void getPredictionEndpointForUS() {
        assertEquals(US_ENDPOINT, CmabClientHelper.getPredictionEndpoint("US"));
    }

    @Test
    public void getPredictionEndpointForEU() {
        assertEquals(EU_ENDPOINT, CmabClientHelper.getPredictionEndpoint("EU"));
    }

    @Test
    public void getPredictionEndpointIsCaseInsensitive() {
        assertEquals(EU_ENDPOINT, CmabClientHelper.getPredictionEndpoint("eu"));
        assertEquals(EU_ENDPOINT, CmabClientHelper.getPredictionEndpoint("Eu"));
        assertEquals(EU_ENDPOINT, CmabClientHelper.getPredictionEndpoint("eU"));
        assertEquals(US_ENDPOINT, CmabClientHelper.getPredictionEndpoint("us"));
        assertEquals(US_ENDPOINT, CmabClientHelper.getPredictionEndpoint("Us"));
    }

    @Test
    public void getPredictionEndpointDefaultsToUSForMissingRegion() {
        assertEquals(US_ENDPOINT, CmabClientHelper.getPredictionEndpoint(null));
        assertEquals(US_ENDPOINT, CmabClientHelper.getPredictionEndpoint(""));
    }

    @Test
    public void getPredictionEndpointReturnsNullForUnsupportedRegion() {
        assertNull(CmabClientHelper.getPredictionEndpoint("APAC"));
        assertNull(CmabClientHelper.getPredictionEndpoint("JP"));
    }

    @Test
    public void euEndpointFormatsRuleId() {
        assertEquals("https://eu.prediction.cmab.optimizely.com/predict/rule_123",
            String.format(CmabClientHelper.getPredictionEndpoint("EU"), "rule_123"));
    }

    @Test
    public void isSupportedRegionForKnownRegions() {
        assertTrue(CmabClientHelper.isSupportedRegion("US"));
        assertTrue(CmabClientHelper.isSupportedRegion("EU"));
        assertTrue(CmabClientHelper.isSupportedRegion("eu"));
        assertTrue(CmabClientHelper.isSupportedRegion("us"));
    }

    @Test
    public void isSupportedRegionForMissingRegion() {
        assertTrue(CmabClientHelper.isSupportedRegion(null));
        assertTrue(CmabClientHelper.isSupportedRegion(""));
    }

    @Test
    public void isSupportedRegionForUnknownRegion() {
        assertFalse(CmabClientHelper.isSupportedRegion("APAC"));
        assertFalse(CmabClientHelper.isSupportedRegion("JP"));
    }
}
