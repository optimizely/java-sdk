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
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class CmabClientHelperTest {

    private static final String DEFAULT_ENDPOINT = "https://prediction.cmab.optimizely.com/predict/%s";
    private static final String EU_ENDPOINT = "https://eu.prediction.cmab.optimizely.com/predict/%s";

    @Test
    public void testPredictionEndpointConstants() {
        assertEquals(DEFAULT_ENDPOINT, CmabClientHelper.CMAB_PREDICTION_ENDPOINT);
        assertEquals(EU_ENDPOINT, CmabClientHelper.CMAB_PREDICTION_ENDPOINT_EU);
        assertEquals("US", CmabClientHelper.REGION_US);
        assertEquals("EU", CmabClientHelper.REGION_EU);
    }

    @Test
    public void testIsSupportedRegionForNullRegion() {
        assertTrue(CmabClientHelper.isSupportedRegion(null));
    }

    @Test
    public void testIsSupportedRegionForUs() {
        assertTrue(CmabClientHelper.isSupportedRegion("US"));
        assertTrue(CmabClientHelper.isSupportedRegion("us"));
        assertTrue(CmabClientHelper.isSupportedRegion("Us"));
    }

    @Test
    public void testIsSupportedRegionForEu() {
        assertTrue(CmabClientHelper.isSupportedRegion("EU"));
        assertTrue(CmabClientHelper.isSupportedRegion("eu"));
        assertTrue(CmabClientHelper.isSupportedRegion("eU"));
    }

    @Test
    public void testIsSupportedRegionForUnsupportedRegions() {
        assertFalse(CmabClientHelper.isSupportedRegion("AP"));
        assertFalse(CmabClientHelper.isSupportedRegion("ap"));
        assertFalse(CmabClientHelper.isSupportedRegion("EU-WEST"));
        assertFalse(CmabClientHelper.isSupportedRegion(" EU"));
    }

    @Test
    public void testIsSupportedRegionForEmptyRegionIsFalse() {
        assertFalse(CmabClientHelper.isSupportedRegion(""));
    }

    @Test
    public void testGetPredictionEndpointForEu() {
        assertEquals(EU_ENDPOINT, CmabClientHelper.getPredictionEndpointForRegion("EU"));
        assertEquals(EU_ENDPOINT, CmabClientHelper.getPredictionEndpointForRegion("eu"));
    }

    @Test
    public void testGetPredictionEndpointForUs() {
        assertEquals(DEFAULT_ENDPOINT, CmabClientHelper.getPredictionEndpointForRegion("US"));
        assertEquals(DEFAULT_ENDPOINT, CmabClientHelper.getPredictionEndpointForRegion("us"));
    }

    @Test
    public void testGetPredictionEndpointForNullRegionIsDefault() {
        assertEquals(DEFAULT_ENDPOINT, CmabClientHelper.getPredictionEndpointForRegion(null));
    }

    @Test
    public void testGetPredictionEndpointForUnknownRegionIsDefault() {
        assertEquals(DEFAULT_ENDPOINT, CmabClientHelper.getPredictionEndpointForRegion("AP"));
        assertEquals(DEFAULT_ENDPOINT, CmabClientHelper.getPredictionEndpointForRegion(""));
    }
}
