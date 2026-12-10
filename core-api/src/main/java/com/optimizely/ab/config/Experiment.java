/**
 *
 *    Copyright 2016-2019, 2021, 2026, Optimizely and contributors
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

import com.fasterxml.jackson.annotation.*;
import com.optimizely.ab.annotations.VisibleForTesting;
import com.optimizely.ab.config.audience.*;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import javax.annotation.concurrent.Immutable;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Represents the Optimizely Experiment configuration.
 *
 * @see <a href="http://developers.optimizely.com/server/reference/index.html#json">Project JSON</a>
 */
@Immutable
@JsonIgnoreProperties(ignoreUnknown = true)
public class Experiment implements ExperimentCore {

    private final String id;
    private final String key;
    private final String status;
    private final String layerId;
    private final String groupId;
    private final String type;
    private final Cmab cmab;

    private final List<String> audienceIds;
    private final Condition<AudienceIdCondition> audienceConditions;
    private final List<Variation> variations;
    private final List<TrafficAllocation> trafficAllocation;

    private final Map<String, Variation> variationKeyToVariationMap;
    private final Map<String, Variation> variationIdToVariationMap;
    private final Map<String, String> userIdToVariationKeyMap;

    public static final String TYPE_AB = "ab";
    public static final String TYPE_MAB = "mab";
    public static final String TYPE_CMAB = "cmab";
    public static final String TYPE_TD = "td";
    public static final String TYPE_FR = "fr";

    public enum ExperimentStatus {
        RUNNING("Running"),
        LAUNCHED("Launched"),
        PAUSED("Paused"),
        NOT_STARTED("Not started"),
        ARCHIVED("Archived");

        private final String experimentStatus;

        ExperimentStatus(String experimentStatus) {
            this.experimentStatus = experimentStatus;
        }

        public String toString() {
            return experimentStatus;
        }
    }

    @VisibleForTesting
    public Experiment(String id, String key, String layerId) {
        this(id, key, null, layerId, Collections.emptyList(), null, Collections.emptyList(), Collections.emptyMap(), Collections.emptyList(), "", null, null);
    }

    @VisibleForTesting
    public Experiment(String id, String key, String status, String layerId,
                      List<String> audienceIds, Condition audienceConditions,
                      List<Variation> variations, Map<String, String> userIdToVariationKeyMap,
                      List<TrafficAllocation> trafficAllocation, String groupId) {
        this(id, key, status, layerId, audienceIds, audienceConditions, variations,
            userIdToVariationKeyMap, trafficAllocation, groupId, null, null); // Default cmab=null, type=null
    }

    @VisibleForTesting
    public Experiment(String id, String key, String status, String layerId,
                      List<String> audienceIds, Condition audienceConditions,
                      List<Variation> variations, Map<String, String> userIdToVariationKeyMap,
                      List<TrafficAllocation> trafficAllocation) {
        this(id, key, status, layerId, audienceIds, audienceConditions, variations,
            userIdToVariationKeyMap, trafficAllocation, "", null, null); // Default groupId="", cmab=null, type=null
    }

    @VisibleForTesting
    public Experiment(String id, String key, String status, String layerId,
                      List<String> audienceIds, Condition audienceConditions,
                      List<Variation> variations, Map<String, String> userIdToVariationKeyMap,
                      List<TrafficAllocation> trafficAllocation,
                      Cmab cmab) {
        this(id, key, status, layerId, audienceIds, audienceConditions, variations,
            userIdToVariationKeyMap, trafficAllocation, "", cmab, null); // Default groupId="" and type=null
    }

    @VisibleForTesting
    public Experiment(String id, String key, String status, String layerId,
                      List<String> audienceIds, Condition audienceConditions,
                      List<Variation> variations, Map<String, String> userIdToVariationKeyMap,
                      List<TrafficAllocation> trafficAllocation, String groupId,
                      Cmab cmab) {
        this(id, key, status, layerId, audienceIds, audienceConditions, variations,
            userIdToVariationKeyMap, trafficAllocation, groupId, cmab, null); // Default type=null
    }

    public Experiment(String id,
                      String key,
                      String status,
                      String layerId,
                      List<String> audienceIds,
                      Condition audienceConditions,
                      List<Variation> variations,
                      Map<String, String> userIdToVariationKeyMap,
                      List<TrafficAllocation> trafficAllocation,
                      Cmab cmab,
                      String type) {
        this(id, key, status, layerId, audienceIds, audienceConditions, variations, userIdToVariationKeyMap, trafficAllocation, "", cmab, type);
    }

    @JsonCreator
    private static Experiment fromJson(@JsonProperty("id") String id,
                                       @JsonProperty("key") String key,
                                       @JsonProperty("status") String status,
                                       @JsonProperty("layerId") String layerId,
                                       @JsonProperty("audienceIds") List<String> audienceIds,
                                       @JsonProperty("audienceConditions") Condition audienceConditions,
                                       @JsonProperty("variations") List<Variation> variations,
                                       @JsonProperty("forcedVariations") Map<String, String> userIdToVariationKeyMap,
                                       @JsonProperty("trafficAllocation") List<TrafficAllocation> trafficAllocation,
                                       @JsonProperty("cmab") Cmab cmab,
                                       @JsonProperty("regionCmab") Cmab regionCmab,
                                       @JsonProperty("type") String type) {
        return new Experiment(id, key, status, layerId, audienceIds, audienceConditions, variations,
            userIdToVariationKeyMap, trafficAllocation, "", Cmab.resolve(cmab, regionCmab), type);
    }

    public Experiment(@Nonnull String id,
                      @Nonnull String key,
                      @Nullable String status,
                      @Nullable String layerId,
                      @Nonnull List<String> audienceIds,
                      @Nullable Condition audienceConditions,
                      @Nonnull List<Variation> variations,
                      @Nonnull Map<String, String> userIdToVariationKeyMap,
                      @Nonnull List<TrafficAllocation> trafficAllocation,
                      @Nonnull String groupId,
                      @Nullable Cmab cmab,
                      @Nullable String type) {
        this.id = id;
        this.key = key;
        this.status = status == null ? ExperimentStatus.NOT_STARTED.toString() : status;
        this.layerId = layerId;
        this.audienceIds = Collections.unmodifiableList(audienceIds);
        this.audienceConditions = audienceConditions;
        this.variations = Collections.unmodifiableList(variations);
        this.trafficAllocation = Collections.unmodifiableList(trafficAllocation);
        this.groupId = groupId;
        this.userIdToVariationKeyMap = userIdToVariationKeyMap;
        this.variationKeyToVariationMap = ProjectConfigUtils.generateNameMapping(variations);
        this.variationIdToVariationMap = ProjectConfigUtils.generateIdMapping(variations);
        this.cmab = cmab;
        this.type = type;
    }

    public String getId() {
        return id;
    }

    public String getKey() {
        return key;
    }

    public String getStatus() {
        return status;
    }

    public String getLayerId() {
        return layerId;
    }

    public List<String> getAudienceIds() {
        return audienceIds;
    }

    public Condition getAudienceConditions() {
        return audienceConditions;
    }

    public List<Variation> getVariations() {
        return variations;
    }

    public Map<String, Variation> getVariationKeyToVariationMap() {
        return variationKeyToVariationMap;
    }

    public Map<String, Variation> getVariationIdToVariationMap() {
        return variationIdToVariationMap;
    }

    public Map<String, String> getUserIdToVariationKeyMap() {
        return userIdToVariationKeyMap;
    }

    public List<TrafficAllocation> getTrafficAllocation() {
        return trafficAllocation;
    }

    public String getGroupId() {
        return groupId;
    }

    @Nullable
    public String getType() {
        return type;
    }

    public Cmab getCmab() {
        return cmab;
    }

    public boolean isActive() {
        return status.equals(ExperimentStatus.RUNNING.toString()) ||
            status.equals(ExperimentStatus.LAUNCHED.toString());
    }

    public boolean isRunning() {
        return status.equals(ExperimentStatus.RUNNING.toString());
    }

    public boolean isLaunched() {
        return status.equals(ExperimentStatus.LAUNCHED.toString());
    }

    @Override
    public String toString() {
        return "Experiment{" +
            "id='" + id + '\'' +
            ", key='" + key + '\'' +
            ", groupId='" + groupId + '\'' +
            ", status='" + status + '\'' +
            ", audienceIds=" + audienceIds +
            ", audienceConditions=" + audienceConditions +
            ", variations=" + variations +
            ", variationKeyToVariationMap=" + variationKeyToVariationMap +
            ", userIdToVariationKeyMap=" + userIdToVariationKeyMap +
            ", trafficAllocation=" + trafficAllocation +
            ", type='" + type + '\'' +
            ", cmab=" + cmab +
            '}';
    }
}
