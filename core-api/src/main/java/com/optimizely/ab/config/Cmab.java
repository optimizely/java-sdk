/**
 *
 *    Copyright 2025-2026, Optimizely and contributors
 *
 *    Licensed under the Apache License, Version 2.0 (the "License");
 *    you may not use this file except in compliance with the License.
 *    You may obtain a copy of the License at
 *
 *        http://www.apache.org/licenses/LICENSE-2.0
 *
 *    Unless required by applicable law or agreed to in writing, software
 *    distributed under the License is distributed on an "AS IS" BASIS,
 *    WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *    See the License for the specific language governing permissions and
 *    limitations under the License.
 */
package com.optimizely.ab.config;

import java.util.List;
import java.util.Objects;

import javax.annotation.Nullable;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
/**
 * Represents the Optimizely Traffic Allocation configuration.
 *
 * @see <a href="http://developers.optimizely.com/server/reference/index.html#json">Project JSON</a>
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class Cmab {

    private final List<String> attributeIds;
    private final int trafficAllocation;
    private final boolean useRegion;

    @JsonCreator
    public Cmab(@JsonProperty("attributeIds") List<String> attributeIds,
                @JsonProperty("trafficAllocation") int trafficAllocation) {
        this(attributeIds, trafficAllocation, false);
    }

    public Cmab(List<String> attributeIds, int trafficAllocation, boolean useRegion) {
        this.attributeIds = attributeIds;
        this.trafficAllocation = trafficAllocation;
        this.useRegion = useRegion;
    }

    /**
     * Resolves the effective CMAB configuration of an experiment from its datafile
     * {@code cmab} and {@code regionCmab} objects. {@code regionCmab} takes precedence
     * and yields a configuration with {@code useRegion=true}.
     *
     * @param cmab       the parsed {@code cmab} object, or null
     * @param regionCmab the parsed {@code regionCmab} object, or null
     * @return the effective CMAB configuration, or null if neither is present
     */
    @Nullable
    public static Cmab resolve(@Nullable Cmab cmab, @Nullable Cmab regionCmab) {
        if (regionCmab != null) {
            return new Cmab(regionCmab.getAttributeIds(), regionCmab.getTrafficAllocation(), true);
        }
        if (cmab != null && cmab.isUseRegion()) {
            return new Cmab(cmab.getAttributeIds(), cmab.getTrafficAllocation(), false);
        }
        return cmab;
    }

    public List<String> getAttributeIds() {
        return attributeIds;
    }

    public int getTrafficAllocation() {
        return trafficAllocation;
    }

    // Derived from the datafile's regionCmab object during parsing; never read from or written to JSON.
    @JsonIgnore
    public boolean isUseRegion() {
        return useRegion;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (obj == null || getClass() != obj.getClass()) return false;
        Cmab cmab = (Cmab) obj;
        return trafficAllocation == cmab.trafficAllocation &&
               useRegion == cmab.useRegion &&
               Objects.equals(attributeIds, cmab.attributeIds);
    }

    @Override
    public int hashCode() {
        return Objects.hash(attributeIds, trafficAllocation, useRegion);
    }

    @Override
    public String toString() {
        return "Cmab{" +
            "attributeIds=" + attributeIds +
            ", trafficAllocation=" + trafficAllocation +
            ", useRegion=" + useRegion +
            '}';
    }
}