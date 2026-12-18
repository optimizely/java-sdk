/****************************************************************************
 * Copyright 2017-2022, 2024, 2026, Optimizely, Inc. and contributors       *
 *                                                                          *
 * Licensed under the Apache License, Version 2.0 (the "License");          *
 * you may not use this file except in compliance with the License.         *
 * You may obtain a copy of the License at                                  *
 *                                                                          *
 *    http://www.apache.org/licenses/LICENSE-2.0                            *
 *                                                                          *
 * Unless required by applicable law or agreed to in writing, software      *
 * distributed under the License is distributed on an "AS IS" BASIS,        *
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. *
 * See the License for the specific language governing permissions and      *
 * limitations under the License.                                           *
 ***************************************************************************/
package com.optimizely.ab.bucketing;

import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import static org.mockito.Matchers.any;
import static org.mockito.Matchers.anyBoolean;
import static org.mockito.Matchers.anyMapOf;
import static org.mockito.Matchers.anyObject;
import static org.mockito.Matchers.anyString;
import static org.mockito.Matchers.eq;
import org.mockito.Mock;
import static org.mockito.Mockito.atMost;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.mockito.junit.MockitoJUnit;
import org.mockito.junit.MockitoRule;

import com.optimizely.ab.Optimizely;
import com.optimizely.ab.OptimizelyDecisionContext;
import com.optimizely.ab.OptimizelyForcedDecision;
import com.optimizely.ab.OptimizelyUserContext;
import com.optimizely.ab.cmab.client.CmabClient;
import com.optimizely.ab.cmab.service.CmabCacheValue;
import com.optimizely.ab.cmab.service.CmabService;
import com.optimizely.ab.cmab.service.CmabDecision;
import com.optimizely.ab.cmab.service.DefaultCmabService;
import com.optimizely.ab.config.Cmab;
import com.google.common.base.Charsets;
import com.google.common.io.Resources;
import com.optimizely.ab.config.DatafileProjectConfig;
import com.optimizely.ab.config.DatafileProjectConfigTestUtils;
import static com.optimizely.ab.config.DatafileProjectConfigTestUtils.noAudienceProjectConfigV3;
import static com.optimizely.ab.config.DatafileProjectConfigTestUtils.validProjectConfigV3;
import static com.optimizely.ab.config.DatafileProjectConfigTestUtils.validProjectConfigV4;
import com.optimizely.ab.config.Experiment;
import com.optimizely.ab.config.FeatureFlag;
import com.optimizely.ab.config.ProjectConfig;
import com.optimizely.ab.config.Rollout;
import com.optimizely.ab.config.TrafficAllocation;
import com.optimizely.ab.config.ValidProjectConfigV4;
import static com.optimizely.ab.config.ValidProjectConfigV4.ATTRIBUTE_HOUSE_KEY;
import static com.optimizely.ab.config.ValidProjectConfigV4.ATTRIBUTE_NATIONALITY_KEY;
import static com.optimizely.ab.config.ValidProjectConfigV4.AUDIENCE_ENGLISH_CITIZENS_VALUE;
import static com.optimizely.ab.config.ValidProjectConfigV4.AUDIENCE_GRYFFINDOR_VALUE;
import static com.optimizely.ab.config.ValidProjectConfigV4.FEATURE_FLAG_BOOLEAN_FEATURE;
import static com.optimizely.ab.config.ValidProjectConfigV4.FEATURE_FLAG_MULTI_VARIATE_FEATURE;
import static com.optimizely.ab.config.ValidProjectConfigV4.FEATURE_FLAG_MULTI_VARIATE_FUTURE_FEATURE;
import static com.optimizely.ab.config.ValidProjectConfigV4.FEATURE_FLAG_MUTEX_GROUP_FEATURE;
import static com.optimizely.ab.config.ValidProjectConfigV4.FEATURE_FLAG_SINGLE_VARIABLE_BOOLEAN;
import static com.optimizely.ab.config.ValidProjectConfigV4.FEATURE_FLAG_SINGLE_VARIABLE_INTEGER;
import static com.optimizely.ab.config.ValidProjectConfigV4.FEATURE_MULTI_VARIATE_FEATURE_KEY;
import static com.optimizely.ab.config.ValidProjectConfigV4.HOLDOUT_BASIC_HOLDOUT;
import static com.optimizely.ab.config.ValidProjectConfigV4.HOLDOUT_TYPEDAUDIENCE_HOLDOUT;
import static com.optimizely.ab.config.ValidProjectConfigV4.HOLDOUT_GLOBAL_EXCLUDE_TARGETED_DELIVERIES;
import static com.optimizely.ab.config.ValidProjectConfigV4.HOLDOUT_LOCAL_EXCLUDE_TARGETED_DELIVERIES;
import static com.optimizely.ab.config.ValidProjectConfigV4.ROLLOUT_2;
import static com.optimizely.ab.config.ValidProjectConfigV4.ROLLOUT_3_EVERYONE_ELSE_RULE;
import static com.optimizely.ab.config.ValidProjectConfigV4.ROLLOUT_3_EVERYONE_ELSE_RULE_ENABLED_VARIATION;
import static com.optimizely.ab.config.ValidProjectConfigV4.VARIATION_HOLDOUT_VARIATION_OFF;
import static com.optimizely.ab.config.ValidProjectConfigV4.generateValidProjectConfigV4_holdout;
import com.optimizely.ab.config.Variation;
import com.optimizely.ab.error.ErrorHandler;
import com.optimizely.ab.internal.Cache;
import com.optimizely.ab.internal.ControlAttribute;
import com.optimizely.ab.internal.LogbackVerifier;
import com.optimizely.ab.optimizelydecision.DecisionReasons;
import com.optimizely.ab.optimizelydecision.DecisionResponse;
import com.optimizely.ab.optimizelydecision.OptimizelyDecideOption;

import ch.qos.logback.classic.Level;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import static junit.framework.TestCase.assertEquals;

public class DecisionServiceTest {

    private static final String genericUserId = "genericUserId";
    private static final String whitelistedUserId = "testUser1";
    private static final String userProfileId = "userProfileId";

    @Rule
    @SuppressFBWarnings("URF_UNREAD_PUBLIC_OR_PROTECTED_FIELD")
    public MockitoRule rule = MockitoJUnit.rule();

    @Mock
    private ErrorHandler mockErrorHandler;

    @Mock
    private CmabService mockCmabService;

    private ProjectConfig noAudienceProjectConfig;
    private ProjectConfig v4ProjectConfig;
    private ProjectConfig validProjectConfig;
    private Experiment whitelistedExperiment;
    private Variation whitelistedVariation;
    private DecisionService decisionService;

    private Optimizely optimizely;

    @Rule
    public LogbackVerifier logbackVerifier = new LogbackVerifier();

    @Before
    public void setUp() throws Exception {
        validProjectConfig = validProjectConfigV3();
        v4ProjectConfig = validProjectConfigV4();
        noAudienceProjectConfig = noAudienceProjectConfigV3();
        whitelistedExperiment = validProjectConfig.getExperimentIdMapping().get("223");
        whitelistedVariation = whitelistedExperiment.getVariationKeyToVariationMap().get("vtag1");
        Bucketer bucketer = new Bucketer();
        decisionService = spy(new DecisionService(bucketer, mockErrorHandler, null, mockCmabService));
        this.optimizely = Optimizely.builder().build();
    }


    //========= getVariation tests =========/

    /**
     * Verify that {@link DecisionService#getVariation(Experiment, OptimizelyUserContext, ProjectConfig)}
     * gives precedence to forced variation bucketing over audience evaluation.
     */
    @Test
    public void getVariationWhitelistedPrecedesAudienceEval() throws Exception {
        Experiment experiment = validProjectConfig.getExperiments().get(0);
        Variation expectedVariation = experiment.getVariations().get(0);

        // user excluded without audiences and whitelisting
        assertNull(decisionService.getVariation(
            experiment,
            optimizely.createUserContext(
                genericUserId,
                Collections.emptyMap()),
            validProjectConfig).getResult());

        logbackVerifier.expectMessage(Level.INFO, "User \"" + whitelistedUserId + "\" is forced in variation \"vtag1\".");

        // no attributes provided for a experiment that has an audience
        assertThat(decisionService.getVariation(experiment, optimizely.createUserContext(whitelistedUserId, Collections.emptyMap()), validProjectConfig).getResult(), is(expectedVariation));

        verify(decisionService).getWhitelistedVariation(eq(experiment), eq(whitelistedUserId));
        verify(decisionService, never()).getStoredVariation(eq(experiment), any(UserProfile.class), any(ProjectConfig.class));
    }

    /**
     * Verify that {@link DecisionService#getVariation(Experiment, OptimizelyUserContext, ProjectConfig)}
     * gives precedence to forced variation bucketing over whitelisting.
     */
    @Test
    public void getForcedVariationBeforeWhitelisting() throws Exception {
        Experiment experiment = validProjectConfig.getExperiments().get(0);
        Variation whitelistVariation = experiment.getVariations().get(0);
        Variation expectedVariation = experiment.getVariations().get(1);

        // user excluded without audiences and whitelisting
        assertNull(decisionService.getVariation(experiment, optimizely.createUserContext(genericUserId, Collections.<String, Object>emptyMap()), validProjectConfig).getResult());

        // set the runtimeForcedVariation
        decisionService.setForcedVariation(experiment, whitelistedUserId, expectedVariation.getKey());
        // no attributes provided for a experiment that has an audience
        assertThat(decisionService.getVariation(experiment, optimizely.createUserContext(whitelistedUserId, Collections.<String, Object>emptyMap()), validProjectConfig).getResult(), is(expectedVariation));

        //verify(decisionService).getForcedVariation(experiment.getKey(), whitelistedUserId);
        verify(decisionService, never()).getStoredVariation(eq(experiment), any(UserProfile.class), any(ProjectConfig.class));
        assertEquals(decisionService.getWhitelistedVariation(experiment, whitelistedUserId).getResult(), whitelistVariation);
        assertTrue(decisionService.setForcedVariation(experiment, whitelistedUserId, null));
        assertNull(decisionService.getForcedVariation(experiment, whitelistedUserId).getResult());
        assertThat(decisionService.getVariation(experiment, optimizely.createUserContext(whitelistedUserId, Collections.<String, Object>emptyMap()), validProjectConfig).getResult(), is(whitelistVariation));
    }

    /**
     * Verify that {@link DecisionService#getVariation(Experiment, OptimizelyUserContext, ProjectConfig)}
     * gives precedence to forced variation bucketing over audience evaluation.
     */
    @Test
    public void getVariationForcedPrecedesAudienceEval() throws Exception {
        Experiment experiment = validProjectConfig.getExperiments().get(0);
        Variation expectedVariation = experiment.getVariations().get(1);

        // user excluded without audiences and whitelisting
        assertNull(decisionService.getVariation(experiment, optimizely.createUserContext(genericUserId, Collections.<String, Object>emptyMap()), validProjectConfig).getResult());

        // set the runtimeForcedVariation
        decisionService.setForcedVariation(experiment, genericUserId, expectedVariation.getKey());
        // no attributes provided for a experiment that has an audience
        assertThat(decisionService.getVariation(experiment, optimizely.createUserContext(genericUserId, Collections.<String, Object>emptyMap()), validProjectConfig).getResult(), is(expectedVariation));

        verify(decisionService, never()).getStoredVariation(eq(experiment), any(UserProfile.class), eq(validProjectConfig));
        assertEquals(decisionService.setForcedVariation(experiment, genericUserId, null), true);
        assertNull(decisionService.getForcedVariation(experiment, genericUserId).getResult());
    }

    /**
     * Verify that {@link DecisionService#getVariation(Experiment, OptimizelyUserContext, ProjectConfig)}
     * gives precedence to forced variation bucketing over user profile.
     */
    @Test
    public void getVariationForcedBeforeUserProfile() throws Exception {
        Experiment experiment = validProjectConfig.getExperiments().get(0);
        Variation variation = experiment.getVariations().get(0);
        Decision decision = new Decision(variation.getId());
        UserProfile userProfile = new UserProfile(userProfileId,
            Collections.singletonMap(experiment.getId(), decision));
        UserProfileService userProfileService = mock(UserProfileService.class);
        when(userProfileService.lookup(userProfileId)).thenReturn(userProfile.toMap());

        CmabService cmabService = mock(CmabService.class);
        DecisionService decisionService = spy(new DecisionService(new Bucketer(), mockErrorHandler, userProfileService, cmabService));

        // ensure that normal users still get excluded from the experiment when they fail audience evaluation
        assertNull(decisionService.getVariation(experiment, optimizely.createUserContext(genericUserId, Collections.<String, Object>emptyMap()), validProjectConfig).getResult());

        // ensure that a user with a saved user profile, sees the same variation regardless of audience evaluation
        assertEquals(variation,
            decisionService.getVariation(experiment, optimizely.createUserContext(userProfileId, Collections.<String, Object>emptyMap()), validProjectConfig).getResult());

        Variation forcedVariation = experiment.getVariations().get(1);
        decisionService.setForcedVariation(experiment, userProfileId, forcedVariation.getKey());
        assertEquals(forcedVariation,
            decisionService.getVariation(experiment, optimizely.createUserContext(userProfileId, Collections.<String, Object>emptyMap()), validProjectConfig).getResult());
        assertTrue(decisionService.setForcedVariation(experiment, userProfileId, null));
        assertNull(decisionService.getForcedVariation(experiment, userProfileId).getResult());
    }

    /**
     * Verify that {@link DecisionService#getVariation(Experiment, OptimizelyUserContext, ProjectConfig)}
     * gives precedence to user profile over audience evaluation.
     */
    @Test
    public void getVariationEvaluatesUserProfileBeforeAudienceTargeting() throws Exception {
        Experiment experiment = validProjectConfig.getExperiments().get(0);
        Variation variation = experiment.getVariations().get(0);
        Decision decision = new Decision(variation.getId());
        UserProfile userProfile = new UserProfile(userProfileId,
            Collections.singletonMap(experiment.getId(), decision));
        UserProfileService userProfileService = mock(UserProfileService.class);
        when(userProfileService.lookup(userProfileId)).thenReturn(userProfile.toMap());

        CmabService cmabService = mock(CmabService.class);
        DecisionService decisionService = spy(new DecisionService(new Bucketer(), mockErrorHandler, userProfileService, cmabService));

        // ensure that normal users still get excluded from the experiment when they fail audience evaluation
        assertNull(decisionService.getVariation(experiment, optimizely.createUserContext(genericUserId, Collections.<String, Object>emptyMap()), validProjectConfig).getResult());

        // ensure that a user with a saved user profile, sees the same variation regardless of audience evaluation
        assertEquals(variation,
            decisionService.getVariation(experiment, optimizely.createUserContext(userProfileId, Collections.<String, Object>emptyMap()), validProjectConfig).getResult());

    }

    /**
     * Verify that {@link DecisionService#getVariation(Experiment, OptimizelyUserContext, ProjectConfig)}
     * gives a null variation on a Experiment that is not running. Set the forced variation.
     * And, test to make sure that after setting forced variation, the getVariation still returns
     * null.
     */
    @Test
    public void getVariationOnNonRunningExperimentWithForcedVariation() {
        Experiment experiment = validProjectConfig.getExperiments().get(1);
        assertFalse(experiment.isRunning());
        Variation variation = experiment.getVariations().get(0);

        // ensure that the not running variation returns null with no forced variation set.
        assertNull(decisionService.getVariation(experiment, optimizely.createUserContext("userId", Collections.<String, Object>emptyMap()), validProjectConfig).getResult());

        // we call getVariation 3 times on an experiment that is not running.
        logbackVerifier.expectMessage(Level.INFO,
            "Experiment \"etag2\" is not running.", 3);

        // set a forced variation on the user that got back null
        assertTrue(decisionService.setForcedVariation(experiment, "userId", variation.getKey()));

        // ensure that a user with a forced variation set
        // still gets back a null variation if the variation is not running.
        assertNull(decisionService.getVariation(experiment, optimizely.createUserContext("userId", Collections.<String, Object>emptyMap()), validProjectConfig).getResult());

        // set the forced variation back to null
        assertTrue(decisionService.setForcedVariation(experiment, "userId", null));
        // test one more time that the getVariation returns null for the experiment that is not running.
        assertNull(decisionService.getVariation(experiment, optimizely.createUserContext("userid", Collections.<String, Object>emptyMap()), validProjectConfig).getResult());


    }

    //========= get Variation for Feature tests =========/

    /**
     * Verify that {@link DecisionService#getVariationForFeature(FeatureFlag, OptimizelyUserContext, ProjectConfig)}
     * returns null when the {@link FeatureFlag} is not used in any experiments or rollouts.
     */
    @Test
    @SuppressFBWarnings("RV_RETURN_VALUE_IGNORED_NO_SIDE_EFFECT")
    public void getVariationForFeatureReturnsNullWhenFeatureFlagExperimentIdsIsEmpty() {
        FeatureFlag emptyFeatureFlag = mock(FeatureFlag.class);
        when(emptyFeatureFlag.getExperimentIds()).thenReturn(Collections.<String>emptyList());
        String featureKey = "testFeatureFlagKey";
        when(emptyFeatureFlag.getKey()).thenReturn(featureKey);
        when(emptyFeatureFlag.getRolloutId()).thenReturn("");

        logbackVerifier.expectMessage(Level.INFO,
            "The feature flag \"" + featureKey + "\" is not used in any experiments.");
        logbackVerifier.expectMessage(Level.INFO,
            "The feature flag \"" + featureKey + "\" is not used in a rollout.");
        logbackVerifier.expectMessage(Level.INFO,
            "The user \"" + genericUserId + "\" was not bucketed into a rollout for feature flag \"" +
                featureKey + "\".");

        FeatureDecision featureDecision = decisionService.getVariationForFeature(
            emptyFeatureFlag,
            optimizely.createUserContext(genericUserId, Collections.<String, Object>emptyMap()),
            validProjectConfig).getResult();
        assertNull(featureDecision.variation);
        assertNull(featureDecision.decisionSource);

        verify(emptyFeatureFlag, times(1)).getExperimentIds();
        verify(emptyFeatureFlag, times(1)).getRolloutId();
        verify(emptyFeatureFlag, times(3)).getKey();
    }

    /**
     * Verify that {@link DecisionService#getVariationForFeature(FeatureFlag, OptimizelyUserContext, ProjectConfig)}
     * returns null when the user is not bucketed into any experiments or rollouts for the {@link FeatureFlag}.
     */
    @Test
    @SuppressFBWarnings("RV_RETURN_VALUE_IGNORED_NO_SIDE_EFFECT")
    public void getVariationForFeatureReturnsNullWhenItGetsNoVariationsForExperimentsAndRollouts() {
        FeatureFlag spyFeatureFlag = spy(FEATURE_FLAG_MULTI_VARIATE_FEATURE);

        // do not bucket to any experiments
        doReturn(DecisionResponse.nullNoReasons()).when(decisionService).getVariation(
            any(Experiment.class),
            any(OptimizelyUserContext.class),
            any(ProjectConfig.class),
            anyObject(),
            anyObject(),
            any(DecisionReasons.class),
            any(DecisionPath.class)
        );
        // do not bucket to any rollouts
        doReturn(DecisionResponse.responseNoReasons(new FeatureDecision(null, null, null))).when(decisionService).getVariationForFeatureInRollout(
            any(FeatureFlag.class),
            any(OptimizelyUserContext.class),
            any(ProjectConfig.class)
        );

        // try to get a variation back from the decision service for the feature flag
        FeatureDecision featureDecision = decisionService.getVariationForFeature(
            spyFeatureFlag,
            optimizely.createUserContext(genericUserId, Collections.emptyMap()),
            validProjectConfig
        ).getResult();
        assertNull(featureDecision.variation);
        assertNull(featureDecision.decisionSource);

        logbackVerifier.expectMessage(Level.INFO,
            "The user \"" + genericUserId + "\" was not bucketed into a rollout for feature flag \"" +
                FEATURE_MULTI_VARIATE_FEATURE_KEY + "\".");

        verify(spyFeatureFlag, times(2)).getExperimentIds();
        verify(spyFeatureFlag, times(2)).getKey();
    }

    /**
     * Verify that {@link DecisionService#getVariationForFeature(FeatureFlag, OptimizelyUserContext, ProjectConfig)}
     * returns the variation of the experiment a user gets bucketed into for an experiment.
     */
    @Test
    @SuppressFBWarnings("RV_RETURN_VALUE_IGNORED_NO_SIDE_EFFECT")
    public void getVariationForFeatureReturnsVariationReturnedFromGetVariation() {
        FeatureFlag spyFeatureFlag = spy(ValidProjectConfigV4.FEATURE_FLAG_MUTEX_GROUP_FEATURE);

        doReturn(DecisionResponse.nullNoReasons()).when(decisionService).getVariation(
            eq(ValidProjectConfigV4.EXPERIMENT_MUTEX_GROUP_EXPERIMENT_1),
            any(OptimizelyUserContext.class),
            any(ProjectConfig.class),
            anyObject(),
            any(DecisionPath.class)
        );

        doReturn(DecisionResponse.responseNoReasons(ValidProjectConfigV4.VARIATION_MUTEX_GROUP_EXP_2_VAR_1)).when(decisionService).getVariation(
            eq(ValidProjectConfigV4.EXPERIMENT_MUTEX_GROUP_EXPERIMENT_2),
            any(OptimizelyUserContext.class),
            any(ProjectConfig.class),
            anyObject(),
            any(DecisionPath.class)
        );

        FeatureDecision featureDecision = decisionService.getVariationForFeature(
            spyFeatureFlag,
            optimizely.createUserContext(genericUserId, Collections.emptyMap()),
            v4ProjectConfig
        ).getResult();
        assertEquals(ValidProjectConfigV4.VARIATION_MUTEX_GROUP_EXP_2_VAR_1, featureDecision.variation);
        assertEquals(FeatureDecision.DecisionSource.FEATURE_TEST, featureDecision.decisionSource);

        verify(spyFeatureFlag, times(2)).getExperimentIds();
        verify(spyFeatureFlag, times(1)).getKey();
    }

    /**
     * Verify that when getting a {@link Variation} for a {@link FeatureFlag} in
     * {@link DecisionService#getVariationForFeature(FeatureFlag, OptimizelyUserContext, ProjectConfig)},
     * check first if the user is bucketed to an {@link Experiment}
     * then check if the user is not bucketed to an experiment,
     * check for a {@link Rollout}.
     */
    @Test
    public void getVariationForFeatureReturnsVariationFromExperimentBeforeRollout() {
        FeatureFlag featureFlag = FEATURE_FLAG_MULTI_VARIATE_FEATURE;
        Experiment featureExperiment = v4ProjectConfig.getExperimentIdMapping().get(featureFlag.getExperimentIds().get(0));
        assertNotNull(featureExperiment);
        Rollout featureRollout = v4ProjectConfig.getRolloutIdMapping().get(featureFlag.getRolloutId());
        Variation experimentVariation = featureExperiment.getVariations().get(0);
        Experiment rolloutExperiment = featureRollout.getExperiments().get(0);
        Variation rolloutVariation = rolloutExperiment.getVariations().get(0);

        // return variation for experiment
        doReturn(DecisionResponse.responseNoReasons(experimentVariation))
            .when(decisionService).getVariation(
            eq(featureExperiment),
            any(OptimizelyUserContext.class),
            any(ProjectConfig.class),
            anyObject(),
            anyObject(),
            any(DecisionReasons.class),
            any(DecisionPath.class)
        );

        // return variation for rollout
        doReturn(DecisionResponse.responseNoReasons(new FeatureDecision(rolloutExperiment, rolloutVariation, FeatureDecision.DecisionSource.ROLLOUT)))
            .when(decisionService).getVariationForFeatureInRollout(
            eq(featureFlag),
            any(OptimizelyUserContext.class),
            any(ProjectConfig.class)
        );

        // make sure we get the right variation back
        FeatureDecision featureDecision = decisionService.getVariationForFeature(
            featureFlag,
            optimizely.createUserContext(genericUserId, Collections.<String, Object>emptyMap()),
            v4ProjectConfig
        ).getResult();
        assertEquals(experimentVariation, featureDecision.variation);
        assertEquals(FeatureDecision.DecisionSource.FEATURE_TEST, featureDecision.decisionSource);

        // make sure we do not even check for rollout bucketing
        verify(decisionService, never()).getVariationForFeatureInRollout(
            any(FeatureFlag.class),
            any(OptimizelyUserContext.class),
            any(ProjectConfig.class)
        );

        // make sure we ask for experiment bucketing once
        verify(decisionService, times(1)).getVariation(
            any(Experiment.class),
            any(OptimizelyUserContext.class),
            any(ProjectConfig.class),
            anyObject(),
            anyObject(),
            any(DecisionReasons.class),
            any(DecisionPath.class)
        );
    }

    /**
     * Verify that when getting a {@link Variation} for a {@link FeatureFlag} in
     * {@link DecisionService#getVariationForFeature(FeatureFlag, OptimizelyUserContext, ProjectConfig)},
     * check first if the user is bucketed to an {@link Rollout}
     * if the user is not bucketed to an experiment.
     */
    @Test
    public void getVariationForFeatureReturnsVariationFromRolloutWhenExperimentFails() {
        FeatureFlag featureFlag = FEATURE_FLAG_MULTI_VARIATE_FEATURE;
        Experiment featureExperiment = v4ProjectConfig.getExperimentIdMapping().get(featureFlag.getExperimentIds().get(0));
        assertNotNull(featureExperiment);
        Rollout featureRollout = v4ProjectConfig.getRolloutIdMapping().get(featureFlag.getRolloutId());
        Experiment rolloutExperiment = featureRollout.getExperiments().get(0);
        Variation rolloutVariation = rolloutExperiment.getVariations().get(0);

        // return variation for experiment
        doReturn(DecisionResponse.nullNoReasons())
            .when(decisionService).getVariation(
            eq(featureExperiment),
            any(OptimizelyUserContext.class),
            any(ProjectConfig.class),
            anyObject(),
            anyObject(),
            any(DecisionReasons.class),
            any(DecisionPath.class)
        );

        // return variation for rollout
        doReturn(DecisionResponse.responseNoReasons(new FeatureDecision(rolloutExperiment, rolloutVariation, FeatureDecision.DecisionSource.ROLLOUT)))
            .when(decisionService).getVariationForFeatureInRollout(
            eq(featureFlag),
            any(OptimizelyUserContext.class),
            any(ProjectConfig.class)
        );

        // make sure we get the right variation back
        FeatureDecision featureDecision = decisionService.getVariationForFeature(
            featureFlag,
            optimizely.createUserContext(genericUserId, Collections.<String, Object>emptyMap()),
            v4ProjectConfig
        ).getResult();
        assertEquals(rolloutVariation, featureDecision.variation);
        assertEquals(FeatureDecision.DecisionSource.ROLLOUT, featureDecision.decisionSource);

        // make sure we do not even check for rollout bucketing
        verify(decisionService, times(1)).getVariationForFeatureInRollout(
            any(FeatureFlag.class),
            any(OptimizelyUserContext.class),
            any(ProjectConfig.class)
        );

        // make sure we ask for experiment bucketing once
        verify(decisionService, times(1)).getVariation(
            any(Experiment.class),
            any(OptimizelyUserContext.class),
            any(ProjectConfig.class),
            anyObject(),
            anyObject(),
            any(DecisionReasons.class),
            any(DecisionPath.class)
        );

        logbackVerifier.expectMessage(
            Level.INFO,
            "The user \"" + genericUserId + "\" was bucketed into a rollout for feature flag \"" +
                featureFlag.getKey() + "\"."
        );
    }

    //========= getVariationForFeatureList tests =========/

    @Test
    public void getVariationsForFeatureListBatchesUpsLoadAndSave() throws Exception {
        Bucketer bucketer = new Bucketer();
        ErrorHandler mockErrorHandler = mock(ErrorHandler.class);
        UserProfileService mockUserProfileService = mock(UserProfileService.class);

        DecisionService decisionService = new DecisionService(bucketer, mockErrorHandler, mockUserProfileService, mockCmabService);

        FeatureFlag featureFlag1 = FEATURE_FLAG_MULTI_VARIATE_FEATURE;
        FeatureFlag featureFlag2 = FEATURE_FLAG_MULTI_VARIATE_FUTURE_FEATURE;
        FeatureFlag featureFlag3 = FEATURE_FLAG_MUTEX_GROUP_FEATURE;

        List<DecisionResponse<FeatureDecision>> decisions = decisionService.getVariationsForFeatureList(
            Arrays.asList(featureFlag1, featureFlag2, featureFlag3),
            optimizely.createUserContext(genericUserId),
            v4ProjectConfig,
            new ArrayList<>()
        );

        assertEquals(decisions.size(), 3);
        verify(mockUserProfileService, times(1)).lookup(genericUserId);
        verify(mockUserProfileService, times(1)).save(anyObject());
    }


    //========= getVariationForFeatureInRollout tests =========/

    /**
     * Verify that {@link DecisionService#getVariationForFeatureInRollout(FeatureFlag, OptimizelyUserContext, ProjectConfig)}
     * returns null when trying to bucket a user into a {@link FeatureFlag}
     * that does not have a {@link Rollout} attached.
     */
    @Test
    public void getVariationForFeatureInRolloutReturnsNullWhenFeatureIsNotAttachedToRollout() {
        FeatureFlag mockFeatureFlag = mock(FeatureFlag.class);
        when(mockFeatureFlag.getRolloutId()).thenReturn("");
        String featureKey = "featureKey";
        when(mockFeatureFlag.getKey()).thenReturn(featureKey);

        FeatureDecision featureDecision = decisionService.getVariationForFeatureInRollout(
            mockFeatureFlag,
            optimizely.createUserContext(genericUserId, Collections.<String, Object>emptyMap()),
            validProjectConfig
        ).getResult();
        assertNull(featureDecision.variation);
        assertNull(featureDecision.decisionSource);

        logbackVerifier.expectMessage(
            Level.INFO,
            "The feature flag \"" + featureKey + "\" is not used in a rollout."
        );
    }

    /**
     * Verify that {@link DecisionService#getVariationForFeatureInRollout(FeatureFlag, OptimizelyUserContext, ProjectConfig)}
     * return null when a user is excluded from every rule of a rollout due to traffic allocation.
     */
    @Test
    public void getVariationForFeatureInRolloutReturnsNullWhenUserIsExcludedFromAllTraffic() {
        Bucketer mockBucketer = mock(Bucketer.class);
        when(mockBucketer.bucket(any(Experiment.class), anyString(), any(ProjectConfig.class))).thenReturn(DecisionResponse.nullNoReasons());

        DecisionService decisionService = new DecisionService(
            mockBucketer,
            mockErrorHandler,
            null,
            mockCmabService
        );

        FeatureDecision featureDecision = decisionService.getVariationForFeatureInRollout(
            FEATURE_FLAG_MULTI_VARIATE_FEATURE,
            optimizely.createUserContext(genericUserId, Collections.singletonMap(ATTRIBUTE_HOUSE_KEY, AUDIENCE_GRYFFINDOR_VALUE)),
            v4ProjectConfig
        ).getResult();
        assertNull(featureDecision.variation);
        assertNull(featureDecision.decisionSource);

        // with fall back bucketing, the user has at most 2 chances to get bucketed with traffic allocation
        // one chance with the audience rollout rule
        // one chance with the everyone else rule
        verify(mockBucketer, atMost(2)).bucket(any(Experiment.class), anyString(), any(ProjectConfig.class));
    }

    /**
     * Verify that {@link DecisionService#getVariationForFeatureInRollout(FeatureFlag, OptimizelyUserContext, ProjectConfig)}
     * returns null when a user is excluded from every rule of a rollout due to targeting
     * and also fails traffic allocation in the everyone else rollout.
     */
    @Test
    public void getVariationForFeatureInRolloutReturnsNullWhenUserFailsAllAudiencesAndTraffic() {
        Bucketer mockBucketer = mock(Bucketer.class);
        when(mockBucketer.bucket(any(Experiment.class), anyString(), any(ProjectConfig.class))).thenReturn(DecisionResponse.nullNoReasons());

        DecisionService decisionService = new DecisionService(mockBucketer, mockErrorHandler, null, mockCmabService);

        FeatureDecision featureDecision = decisionService.getVariationForFeatureInRollout(
            FEATURE_FLAG_MULTI_VARIATE_FEATURE,
            optimizely.createUserContext(genericUserId, Collections.<String, Object>emptyMap()),
            v4ProjectConfig
        ).getResult();
        assertNull(featureDecision.variation);
        assertNull(featureDecision.decisionSource);

        // user is only bucketed once for the everyone else rule
        verify(mockBucketer, times(1)).bucket(any(Experiment.class), anyString(), any(ProjectConfig.class));
    }

    /**
     * Verify that {@link DecisionService#getVariationForFeatureInRollout(FeatureFlag, OptimizelyUserContext, ProjectConfig)}
     * returns the variation of "Everyone Else" rule
     * when the user fails targeting for all rules, but is bucketed into the "Everyone Else" rule.
     */
    @Test
    public void getVariationForFeatureInRolloutReturnsVariationWhenUserFailsAllAudienceButSatisfiesTraffic() {
        Bucketer mockBucketer = mock(Bucketer.class);
        Rollout rollout = ROLLOUT_2;
        Experiment everyoneElseRule = rollout.getExperiments().get(rollout.getExperiments().size() - 1);
        Variation expectedVariation = everyoneElseRule.getVariations().get(0);
        when(mockBucketer.bucket(eq(everyoneElseRule), anyString(), any(ProjectConfig.class))).thenReturn(DecisionResponse.responseNoReasons(expectedVariation));

        DecisionService decisionService = new DecisionService(
            mockBucketer,
            mockErrorHandler,
            null,
            mockCmabService
        );

        FeatureDecision featureDecision = decisionService.getVariationForFeatureInRollout(
            FEATURE_FLAG_MULTI_VARIATE_FEATURE,
            optimizely.createUserContext(genericUserId, Collections.<String, Object>emptyMap()),
            v4ProjectConfig
        ).getResult();
        logbackVerifier.expectMessage(Level.DEBUG, "Evaluating audiences for rule \"1\": [3468206642].");
        logbackVerifier.expectMessage(Level.INFO, "Audiences for rule \"1\" collectively evaluated to null.");
        logbackVerifier.expectMessage(Level.DEBUG, "Evaluating audiences for rule \"2\": [3988293898].");
        logbackVerifier.expectMessage(Level.INFO, "Audiences for rule \"2\" collectively evaluated to null.");
        logbackVerifier.expectMessage(Level.DEBUG, "Evaluating audiences for rule \"3\": [4194404272].");
        logbackVerifier.expectMessage(Level.INFO, "Audiences for rule \"3\" collectively evaluated to null.");
        logbackVerifier.expectMessage(Level.DEBUG, "User \"genericUserId\" meets conditions for targeting rule \"Everyone Else\".");

        assertEquals(expectedVariation, featureDecision.variation);
        assertEquals(FeatureDecision.DecisionSource.ROLLOUT, featureDecision.decisionSource);

        // verify user is only bucketed once for everyone else rule
        verify(mockBucketer, times(1)).bucket(any(Experiment.class), anyString(), any(ProjectConfig.class));
    }

    /**
     * Verify that {@link DecisionService#getVariationForFeatureInRollout(FeatureFlag, OptimizelyUserContext, ProjectConfig)}
     * returns the variation of "Everyone Else" rule
     * when the user passes targeting for a rule, but was failed the traffic allocation for that rule,
     * and is bucketed successfully into the "Everyone Else" rule.
     */
    @Test
    public void getVariationForFeatureInRolloutReturnsVariationWhenUserFailsTrafficInRuleAndPassesInEveryoneElse() {
        Bucketer mockBucketer = mock(Bucketer.class);
        Rollout rollout = ROLLOUT_2;
        Experiment everyoneElseRule = rollout.getExperiments().get(rollout.getExperiments().size() - 1);
        Variation expectedVariation = everyoneElseRule.getVariations().get(0);
        when(mockBucketer.bucket(any(Experiment.class), anyString(), any(ProjectConfig.class))).thenReturn(DecisionResponse.nullNoReasons());
        when(mockBucketer.bucket(eq(everyoneElseRule), anyString(), any(ProjectConfig.class))).thenReturn(DecisionResponse.responseNoReasons(expectedVariation));

        DecisionService decisionService = new DecisionService(
            mockBucketer,
            mockErrorHandler,
            null,
            mockCmabService
        );

        FeatureDecision featureDecision = decisionService.getVariationForFeatureInRollout(
            FEATURE_FLAG_MULTI_VARIATE_FEATURE,
            optimizely.createUserContext(genericUserId, Collections.singletonMap(ATTRIBUTE_HOUSE_KEY, AUDIENCE_GRYFFINDOR_VALUE)),
            v4ProjectConfig
        ).getResult();
        assertEquals(expectedVariation, featureDecision.variation);
        assertEquals(FeatureDecision.DecisionSource.ROLLOUT, featureDecision.decisionSource);

        logbackVerifier.expectMessage(Level.DEBUG, "User \"genericUserId\" meets conditions for targeting rule \"Everyone Else\".");

        // verify user is only bucketed once for everyone else rule
        verify(mockBucketer, times(2)).bucket(any(Experiment.class), anyString(), any(ProjectConfig.class));
    }

    /**
     * Verify that {@link DecisionService#getVariationForFeatureInRollout(FeatureFlag, OptimizelyUserContext, ProjectConfig)}
     * returns the variation of "Everyone Else" rule
     * when the user passes targeting for a rule, but was failed the traffic allocation for that rule,
     * and is bucketed successfully into the "Everyone Else" rule.
     * Fallback bucketing should not evaluate any other audiences.
     * Even though the user would satisfy a later rollout rule, they are never evaluated for it or bucketed into it.
     */
    @Test
    public void getVariationForFeatureInRolloutReturnsVariationWhenUserFailsTrafficInRuleButWouldPassForAnotherRuleAndPassesInEveryoneElse() {
        Bucketer mockBucketer = mock(Bucketer.class);
        Rollout rollout = ROLLOUT_2;
        Experiment englishCitizensRule = rollout.getExperiments().get(2);
        Variation englishCitizenVariation = englishCitizensRule.getVariations().get(0);
        Experiment everyoneElseRule = rollout.getExperiments().get(rollout.getExperiments().size() - 1);
        Variation expectedVariation = everyoneElseRule.getVariations().get(0);
        when(mockBucketer.bucket(any(Experiment.class), anyString(), any(ProjectConfig.class))).thenReturn(DecisionResponse.nullNoReasons());
        when(mockBucketer.bucket(eq(everyoneElseRule), anyString(), any(ProjectConfig.class))).thenReturn(DecisionResponse.responseNoReasons(expectedVariation));
        when(mockBucketer.bucket(eq(englishCitizensRule), anyString(), any(ProjectConfig.class))).thenReturn(DecisionResponse.responseNoReasons(englishCitizenVariation));

        DecisionService decisionService = new DecisionService(
            mockBucketer,
            mockErrorHandler,
            null,
            mockCmabService
        );

        FeatureDecision featureDecision = decisionService.getVariationForFeatureInRollout(
            FEATURE_FLAG_MULTI_VARIATE_FEATURE,
            optimizely.createUserContext(genericUserId, DatafileProjectConfigTestUtils.createMapOfObjects(
                DatafileProjectConfigTestUtils.createListOfObjects(
                    ATTRIBUTE_HOUSE_KEY, ATTRIBUTE_NATIONALITY_KEY
                ),
                DatafileProjectConfigTestUtils.createListOfObjects(
                    AUDIENCE_GRYFFINDOR_VALUE, AUDIENCE_ENGLISH_CITIZENS_VALUE
                )
            )),
            v4ProjectConfig
        ).getResult();
        assertEquals(expectedVariation, featureDecision.variation);
        assertEquals(FeatureDecision.DecisionSource.ROLLOUT, featureDecision.decisionSource);

        // verify user is only bucketed once for everyone else rule
        verify(mockBucketer, times(2)).bucket(any(Experiment.class), anyString(), any(ProjectConfig.class));
    }

    /**
     * Verify that {@link DecisionService#getVariationForFeatureInRollout(FeatureFlag, OptimizelyUserContext, ProjectConfig)}
     * returns the variation of "English Citizens" rule
     * when the user fails targeting for previous rules, but passes targeting and traffic for Rule 3.
     */
    @Test
    public void getVariationForFeatureInRolloutReturnsVariationWhenUserFailsTargetingInPreviousRulesButPassesRule3() {
        Bucketer mockBucketer = mock(Bucketer.class);
        Rollout rollout = ROLLOUT_2;
        Experiment englishCitizensRule = rollout.getExperiments().get(2);
        Variation englishCitizenVariation = englishCitizensRule.getVariations().get(0);
        Experiment everyoneElseRule = rollout.getExperiments().get(rollout.getExperiments().size() - 1);
        Variation everyoneElseVariation = everyoneElseRule.getVariations().get(0);
        when(mockBucketer.bucket(any(Experiment.class), anyString(), any(ProjectConfig.class))).thenReturn(DecisionResponse.nullNoReasons());
        when(mockBucketer.bucket(eq(everyoneElseRule), anyString(), any(ProjectConfig.class))).thenReturn(DecisionResponse.responseNoReasons(everyoneElseVariation));
        when(mockBucketer.bucket(eq(englishCitizensRule), anyString(), any(ProjectConfig.class))).thenReturn(DecisionResponse.responseNoReasons(englishCitizenVariation));

        DecisionService decisionService = new DecisionService(mockBucketer, mockErrorHandler, null, mockCmabService);

        FeatureDecision featureDecision = decisionService.getVariationForFeatureInRollout(
            FEATURE_FLAG_MULTI_VARIATE_FEATURE,
            optimizely.createUserContext(genericUserId, Collections.singletonMap(ATTRIBUTE_NATIONALITY_KEY, AUDIENCE_ENGLISH_CITIZENS_VALUE)),
            v4ProjectConfig
        ).getResult();
        assertEquals(englishCitizenVariation, featureDecision.variation);
        assertEquals(FeatureDecision.DecisionSource.ROLLOUT, featureDecision.decisionSource);
        logbackVerifier.expectMessage(Level.INFO, "Audiences for rule \"2\" collectively evaluated to null");
        logbackVerifier.expectMessage(Level.DEBUG, "Evaluating audiences for rule \"3\": [4194404272].");
        logbackVerifier.expectMessage(Level.DEBUG, "Starting to evaluate audience \"4194404272\" with conditions: [and, [or, [or, {name='nationality', type='custom_attribute', match='exact', value='English'}]]].");
        logbackVerifier.expectMessage(Level.DEBUG, "Audience \"4194404272\" evaluated to true.");
        logbackVerifier.expectMessage(Level.INFO, "Audiences for rule \"3\" collectively evaluated to true");
        // verify user is only bucketed once for everyone else rule
        verify(mockBucketer, times(1)).bucket(any(Experiment.class), anyString(), any(ProjectConfig.class));
    }

    @Test
    public void getVariationFromDeliveryRuleTest() {
        int index = 3;
        List<Experiment> rules = ROLLOUT_2.getExperiments();
        Experiment experiment = ROLLOUT_2.getExperiments().get(index);
        Variation expectedVariation = null;
        for (Variation variation : experiment.getVariations()) {
            if (variation.getKey().equals("3137445031")) {
                expectedVariation = variation;
            }
        }
        DecisionResponse<AbstractMap.SimpleEntry> decisionResponse = decisionService.getVariationFromDeliveryRule(
            v4ProjectConfig,
            FEATURE_FLAG_MULTI_VARIATE_FEATURE.getKey(),
            rules,
            index,
            optimizely.createUserContext(genericUserId, Collections.singletonMap(ATTRIBUTE_NATIONALITY_KEY, AUDIENCE_ENGLISH_CITIZENS_VALUE))
        );

        FeatureDecision featureDecision = (FeatureDecision) decisionResponse.getResult().getKey();
        Boolean skipToEveryoneElse = (Boolean) decisionResponse.getResult().getValue();
        assertNotNull(decisionResponse.getResult());
        assertNotNull(featureDecision);
        assertNotNull(expectedVariation);
        assertEquals(expectedVariation, featureDecision.variation);
        assertFalse(skipToEveryoneElse);
    }

    @Test
    public void validatedForcedDecisionWithRuleKey() {
        String userId = "testUser1";
        String ruleKey = "2637642575";
        String flagKey = "multi_variate_feature";
        String variationKey = "2346257680";
        OptimizelyUserContext optimizelyUserContext = new OptimizelyUserContext(
            optimizely,
            userId,
            Collections.emptyMap());

        OptimizelyDecisionContext optimizelyDecisionContext = new OptimizelyDecisionContext(flagKey, ruleKey);
        OptimizelyForcedDecision optimizelyForcedDecision = new OptimizelyForcedDecision(variationKey);

        optimizelyUserContext.setForcedDecision(optimizelyDecisionContext, optimizelyForcedDecision);
        DecisionResponse<Variation> response = decisionService.validatedForcedDecision(optimizelyDecisionContext, v4ProjectConfig, optimizelyUserContext);
        Variation variation = response.getResult();
        assertEquals(variationKey, variation.getKey());
    }

    @Test
    public void validatedForcedDecisionWithoutRuleKey() {
        String userId = "testUser1";
        String flagKey = "multi_variate_feature";
        String variationKey = "521740985";
        OptimizelyUserContext optimizelyUserContext = new OptimizelyUserContext(
            optimizely,
            userId,
            Collections.emptyMap());

        OptimizelyDecisionContext optimizelyDecisionContext = new OptimizelyDecisionContext(flagKey, null);
        OptimizelyForcedDecision optimizelyForcedDecision = new OptimizelyForcedDecision(variationKey);

        optimizelyUserContext.setForcedDecision(optimizelyDecisionContext, optimizelyForcedDecision);
        DecisionResponse<Variation> response = decisionService.validatedForcedDecision(optimizelyDecisionContext, v4ProjectConfig, optimizelyUserContext);
        Variation variation = response.getResult();
        assertEquals(variationKey, variation.getKey());
    }

    //========= white list tests =========/

    /**
     * Test {@link DecisionService#getWhitelistedVariation(Experiment, String)} correctly returns a whitelisted variation.
     */
    @Test
    public void getWhitelistedReturnsForcedVariation() {
        logbackVerifier.expectMessage(Level.INFO, "User \"" + whitelistedUserId + "\" is forced in variation \""
            + whitelistedVariation.getKey() + "\".");
        assertEquals(whitelistedVariation, decisionService.getWhitelistedVariation(whitelistedExperiment, whitelistedUserId).getResult());
    }

    /**
     * Verify that {@link DecisionService#getWhitelistedVariation(Experiment, String)} returns null
     * when an invalid variation key is found in the forced variations mapping.
     */
    @Test
    public void getWhitelistedWithInvalidVariation() throws Exception {
        String userId = "testUser1";
        String invalidVariationKey = "invalidVarKey";

        List<Variation> variations = Collections.singletonList(
            new Variation("1", "var1")
        );

        List<TrafficAllocation> trafficAllocations = Collections.singletonList(
            new TrafficAllocation("1", 1000)
        );

        Map<String, String> userIdToVariationKeyMap = Collections.singletonMap(userId, invalidVariationKey);

        Experiment experiment = new Experiment("1234", "exp_key", "Running", "1", Collections.<String>emptyList(),
            null, variations, userIdToVariationKeyMap, trafficAllocations);

        logbackVerifier.expectMessage(
            Level.ERROR,
            "Variation \"" + invalidVariationKey + "\" is not in the datafile. Not activating user \"" + userId + "\".");

        assertNull(decisionService.getWhitelistedVariation(experiment, userId).getResult());
    }

    /**
     * Verify that {@link DecisionService#getWhitelistedVariation(Experiment, String)} returns null when user is not whitelisted.
     */
    @Test
    public void getWhitelistedReturnsNullWhenUserIsNotWhitelisted() throws Exception {
        assertNull(decisionService.getWhitelistedVariation(whitelistedExperiment, genericUserId).getResult());
    }

    //========= User Profile tests =========/

    /**
     * Verify that {@link DecisionService#getStoredVariation(Experiment, UserProfile, ProjectConfig)} returns a variation that is
     * stored in the provided {@link UserProfile}.
     */
    @SuppressFBWarnings
    @Test
    public void bucketReturnsVariationStoredInUserProfile() throws Exception {
        final Experiment experiment = noAudienceProjectConfig.getExperiments().get(0);
        final Variation variation = experiment.getVariations().get(0);
        Decision decision = new Decision(variation.getId());

        UserProfile userProfile = new UserProfile(userProfileId,
            Collections.singletonMap(experiment.getId(), decision));
        UserProfileService userProfileService = mock(UserProfileService.class);
        when(userProfileService.lookup(userProfileId)).thenReturn(userProfile.toMap());

        Bucketer bucketer = new Bucketer();
        DecisionService decisionService = new DecisionService(bucketer, mockErrorHandler, userProfileService, mockCmabService);

        logbackVerifier.expectMessage(Level.INFO,
            "Returning previously activated variation \"" + variation.getKey() + "\" of experiment \"" + experiment.getKey() + "\""
                + " for user \"" + userProfileId + "\" from user profile.");

        // ensure user with an entry in the user profile is bucketed into the corresponding stored variation
        assertEquals(variation,
            decisionService.getVariation(experiment, optimizely.createUserContext(userProfileId, Collections.emptyMap()), noAudienceProjectConfig).getResult());

        verify(userProfileService).lookup(userProfileId);
    }

    /**
     * Verify that {@link DecisionService#getStoredVariation(Experiment, UserProfile, ProjectConfig)} returns null and logs properly
     * when there is no stored variation for that user in that {@link Experiment} in the {@link UserProfileService}.
     */
    @Test
    public void getStoredVariationLogsWhenLookupReturnsNull() throws Exception {
        final Experiment experiment = noAudienceProjectConfig.getExperiments().get(0);

        Bucketer bucketer = new Bucketer();
        UserProfileService userProfileService = mock(UserProfileService.class);
        UserProfile userProfile = new UserProfile(userProfileId, Collections.<String, Decision>emptyMap());
        when(userProfileService.lookup(userProfileId)).thenReturn(userProfile.toMap());

        DecisionService decisionService = new DecisionService(bucketer, mockErrorHandler, userProfileService, mockCmabService);

        logbackVerifier.expectMessage(Level.INFO, "No previously activated variation of experiment " +
            "\"" + experiment.getKey() + "\" for user \"" + userProfileId + "\" found in user profile.");

        assertNull(decisionService.getStoredVariation(experiment, userProfile, noAudienceProjectConfig).getResult());
    }

    /**
     * Verify that {@link DecisionService#getStoredVariation(Experiment, UserProfile, ProjectConfig)} returns null
     * when a {@link UserProfile} is present, contains a decision for the experiment in question,
     * but the variation ID for that decision does not exist in the datafile.
     */
    @Test
    public void getStoredVariationReturnsNullWhenVariationIsNoLongerInConfig() throws Exception {
        final Experiment experiment = noAudienceProjectConfig.getExperiments().get(0);
        final String storedVariationId = "missingVariation";
        final Decision storedDecision = new Decision(storedVariationId);
        final Map<String, Decision> storedDecisions = new HashMap<String, Decision>();
        storedDecisions.put(experiment.getId(), storedDecision);
        final UserProfile storedUserProfile = new UserProfile(userProfileId,
            storedDecisions);

        Bucketer bucketer = mock(Bucketer.class);
        UserProfileService userProfileService = mock(UserProfileService.class);
        when(userProfileService.lookup(userProfileId)).thenReturn(storedUserProfile.toMap());

        DecisionService decisionService = new DecisionService(bucketer, mockErrorHandler, userProfileService, mockCmabService);

        logbackVerifier.expectMessage(Level.INFO,
            "User \"" + userProfileId + "\" was previously bucketed into variation with ID \"" + storedVariationId + "\" for " +
                "experiment \"" + experiment.getKey() + "\", but no matching variation " +
                "was found for that user. We will re-bucket the user.");

        assertNull(decisionService.getStoredVariation(experiment, storedUserProfile, noAudienceProjectConfig).getResult());
    }

    /**
     * Verify that {@link DecisionService#getVariation(Experiment, OptimizelyUserContext, ProjectConfig)}
     * saves a {@link Variation}of an {@link Experiment} for a user when a {@link UserProfileService} is present.
     */
    @SuppressFBWarnings
    @Test
    public void getVariationSavesBucketedVariationIntoUserProfile() throws Exception {
        final Experiment experiment = noAudienceProjectConfig.getExperiments().get(0);
        final Variation variation = experiment.getVariations().get(0);
        Decision decision = new Decision(variation.getId());

        UserProfileService userProfileService = mock(UserProfileService.class);
        UserProfile originalUserProfile = new UserProfile(userProfileId,
            new HashMap<String, Decision>());
        when(userProfileService.lookup(userProfileId)).thenReturn(originalUserProfile.toMap());
        UserProfile expectedUserProfile = new UserProfile(userProfileId,
            Collections.singletonMap(experiment.getId(), decision));

        Bucketer mockBucketer = mock(Bucketer.class);
        when(mockBucketer.bucket(eq(experiment), eq(userProfileId), eq(noAudienceProjectConfig), any(DecisionPath.class))).thenReturn(DecisionResponse.responseNoReasons(variation));

        DecisionService decisionService = new DecisionService(mockBucketer, mockErrorHandler, userProfileService, mockCmabService);

        assertEquals(variation, decisionService.getVariation(
            experiment, optimizely.createUserContext(userProfileId, Collections.emptyMap()), noAudienceProjectConfig).getResult()
        );
        logbackVerifier.expectMessage(Level.INFO,
            String.format("Updated variation \"%s\" of experiment \"%s\" for user \"" + userProfileId + "\".", variation.getId(),
                experiment.getId()));

        logbackVerifier.expectMessage(Level.INFO,
            String.format("Saved user profile of user \"%s\".", userProfileId));

        verify(userProfileService).save(eq(expectedUserProfile.toMap()));
    }

    /**
     * Verify that {@link DecisionService#getVariation(Experiment, OptimizelyUserContext, ProjectConfig)} logs correctly
     * when a {@link UserProfileService} is present but fails to save an activation.
     */
    @Test
    public void bucketLogsCorrectlyWhenUserProfileFailsToSave() throws Exception {
        final Experiment experiment = noAudienceProjectConfig.getExperiments().get(0);
        final Variation variation = experiment.getVariations().get(0);
        Decision decision = new Decision(variation.getId());
        Bucketer bucketer = new Bucketer();
        UserProfileService userProfileService = mock(UserProfileService.class);
        doThrow(new Exception()).when(userProfileService).save(anyMapOf(String.class, Object.class));

        Map<String, Decision> experimentBucketMap = new HashMap<String, Decision>();
        experimentBucketMap.put(experiment.getId(), decision);
        UserProfile expectedUserProfile = new UserProfile(userProfileId,
            experimentBucketMap);
        UserProfile saveUserProfile = new UserProfile(userProfileId,
            new HashMap<String, Decision>());

        CmabService cmabService = mock(CmabService.class);
        DecisionService decisionService = new DecisionService(bucketer, mockErrorHandler, userProfileService, cmabService);


        decisionService.saveVariation(experiment, variation, saveUserProfile);

        logbackVerifier.expectMessage(Level.WARN,
            String.format("Failed to save variation \"%s\" of experiment \"%s\" for user \"" + userProfileId + "\".", variation.getId(),
                experiment.getId()));

        verify(userProfileService).save(eq(expectedUserProfile.toMap()));
    }

    /**
     * Verify that a {@link UserProfile} is saved when the user is brand new and did not have anything returned from
     * {@link UserProfileService#lookup(String)}.
     */
    @Test
    public void getVariationSavesANewUserProfile() throws Exception {
        final Experiment experiment = noAudienceProjectConfig.getExperiments().get(0);
        final Variation variation = experiment.getVariations().get(0);
        final Decision decision = new Decision(variation.getId());
        final UserProfile expectedUserProfile = new UserProfile(userProfileId,
            Collections.singletonMap(experiment.getId(), decision));

        Bucketer bucketer = mock(Bucketer.class);
        UserProfileService userProfileService = mock(UserProfileService.class);
        DecisionService decisionService = new DecisionService(bucketer, mockErrorHandler, userProfileService, mockCmabService);

        when(bucketer.bucket(eq(experiment), eq(userProfileId), eq(noAudienceProjectConfig), any(DecisionPath.class))).thenReturn(DecisionResponse.responseNoReasons(variation));
        when(userProfileService.lookup(userProfileId)).thenReturn(null);

        assertEquals(variation, decisionService.getVariation(experiment, optimizely.createUserContext(userProfileId, Collections.emptyMap()), noAudienceProjectConfig).getResult());
        verify(userProfileService).save(expectedUserProfile.toMap());
    }

    @Test
    public void getVariationBucketingId() throws Exception {
        Bucketer bucketer = mock(Bucketer.class);
        DecisionService decisionService = spy(new DecisionService(bucketer, mockErrorHandler, null, mockCmabService));
        Experiment experiment = validProjectConfig.getExperiments().get(0);
        Variation expectedVariation = experiment.getVariations().get(0);

        when(bucketer.bucket(eq(experiment), eq("bucketId"), eq(validProjectConfig), any(DecisionPath.class))).thenReturn(DecisionResponse.responseNoReasons(expectedVariation));

        Map<String, Object> attr = new HashMap();
        attr.put(ControlAttribute.BUCKETING_ATTRIBUTE.toString(), "bucketId");
        // user excluded without audiences and whitelisting
        assertThat(decisionService.getVariation(experiment, optimizely.createUserContext(genericUserId, attr), validProjectConfig).getResult(), is(expectedVariation));

    }

    /**
     * Verify that {@link DecisionService#getVariationForFeatureInRollout(FeatureFlag, OptimizelyUserContext, ProjectConfig)}
     * uses bucketing ID to bucket the user into rollouts.
     */
    @Test
    public void getVariationForRolloutWithBucketingId() {
        Experiment rolloutRuleExperiment = ROLLOUT_3_EVERYONE_ELSE_RULE;
        Variation rolloutVariation = ROLLOUT_3_EVERYONE_ELSE_RULE_ENABLED_VARIATION;
        FeatureFlag featureFlag = FEATURE_FLAG_SINGLE_VARIABLE_INTEGER;
        String bucketingId = "user_bucketing_id";
        String userId = "user_id";
        Map<String, Object> attributes = new HashMap();
        attributes.put(ControlAttribute.BUCKETING_ATTRIBUTE.toString(), bucketingId);

        Bucketer bucketer = mock(Bucketer.class);
        when(bucketer.bucket(eq(rolloutRuleExperiment), eq(userId), eq(v4ProjectConfig))).thenReturn(DecisionResponse.nullNoReasons());
        when(bucketer.bucket(eq(rolloutRuleExperiment), eq(bucketingId), eq(v4ProjectConfig))).thenReturn(DecisionResponse.responseNoReasons(rolloutVariation));

        DecisionService decisionService = spy(new DecisionService(
            bucketer,
            mockErrorHandler,
            null,
            mockCmabService
        ));

        FeatureDecision expectedFeatureDecision = new FeatureDecision(
            rolloutRuleExperiment,
            rolloutVariation,
            FeatureDecision.DecisionSource.ROLLOUT);

        FeatureDecision featureDecision = decisionService.getVariationForFeature(featureFlag, optimizely.createUserContext(userId, attributes), v4ProjectConfig).getResult();

        assertEquals(expectedFeatureDecision, featureDecision);
    }

    /**
     * Invalid User IDs
     * <p>
     * User ID is null
     * User ID is an empty string
     * Invalid Experiment IDs
     * <p>
     * Experiment key does not exist in the datafile
     * Experiment key is null
     * Experiment key is an empty string
     * Invalid Variation IDs [set only]
     * <p>
     * Variation key does not exist in the datafile
     * Variation key is null
     * Variation key is an empty string
     * Multiple set calls [set only]
     * <p>
     * Call set variation with different variations on one user/experiment to confirm that each set is expected.
     * Set variation on multiple variations for one user.
     * Set variations for multiple users.
     */
    /* UserID test */
    @Test
    @SuppressFBWarnings("NP")
    public void setForcedVariationNullUserId() {
        Experiment experiment = validProjectConfig.getExperimentKeyMapping().get("etag1");
        boolean b = decisionService.setForcedVariation(experiment, null, "vtag1");
        assertFalse(b);
    }

    @Test
    @SuppressFBWarnings("NP")
    public void getForcedVariationNullUserId() {
        Experiment experiment = validProjectConfig.getExperimentKeyMapping().get("etag1");
        assertNull(decisionService.getForcedVariation(experiment, null).getResult());
    }

    @Test
    public void setForcedVariationEmptyUserId() {
        Experiment experiment = validProjectConfig.getExperimentKeyMapping().get("etag1");
        assertTrue(decisionService.setForcedVariation(experiment, "", "vtag1"));
    }

    @Test
    public void getForcedVariationEmptyUserId() {
        Experiment experiment = validProjectConfig.getExperimentKeyMapping().get("etag1");
        assertNull(decisionService.getForcedVariation(experiment, "").getResult());
    }

    /* Invalid Variation Id (set only */
    @Test
    public void setForcedVariationWrongVariationKey() {
        Experiment experiment = validProjectConfig.getExperimentKeyMapping().get("etag1");
        assertFalse(decisionService.setForcedVariation(experiment, "testUser1", "vtag3"));
    }

    @Test
    public void setForcedVariationNullVariationKey() {
        Experiment experiment = validProjectConfig.getExperimentKeyMapping().get("etag1");
        assertFalse(decisionService.setForcedVariation(experiment, "testUser1", null));
        assertNull(decisionService.getForcedVariation(experiment, "testUser1").getResult());
    }

    @Test
    public void setForcedVariationEmptyVariationKey() {
        Experiment experiment = validProjectConfig.getExperimentKeyMapping().get("etag1");
        assertFalse(decisionService.setForcedVariation(experiment, "testUser1", ""));
    }

    /* Multiple set calls (set only */
    @Test
    public void setForcedVariationDifferentVariations() {
        Experiment experiment = validProjectConfig.getExperimentKeyMapping().get("etag1");
        assertTrue(decisionService.setForcedVariation(experiment, "testUser1", "vtag1"));
        assertTrue(decisionService.setForcedVariation(experiment, "testUser1", "vtag2"));
        assertEquals(decisionService.getForcedVariation(experiment, "testUser1").getResult().getKey(), "vtag2");
        assertTrue(decisionService.setForcedVariation(experiment, "testUser1", null));
    }

    @Test
    public void setForcedVariationMultipleVariationsExperiments() {
        Experiment experiment1 = validProjectConfig.getExperimentKeyMapping().get("etag1");
        Experiment experiment2 = validProjectConfig.getExperimentKeyMapping().get("etag2");

        assertTrue(decisionService.setForcedVariation(experiment1, "testUser1", "vtag1"));
        assertTrue(decisionService.setForcedVariation(experiment1, "testUser2", "vtag2"));

        assertTrue(decisionService.setForcedVariation(experiment2, "testUser1", "vtag3"));
        assertTrue(decisionService.setForcedVariation(experiment2, "testUser2", "vtag4"));

        assertEquals(decisionService.getForcedVariation(experiment1, "testUser1").getResult().getKey(), "vtag1");
        assertEquals(decisionService.getForcedVariation(experiment1, "testUser2").getResult().getKey(), "vtag2");

        assertEquals(decisionService.getForcedVariation(experiment2, "testUser1").getResult().getKey(), "vtag3");
        assertEquals(decisionService.getForcedVariation(experiment2, "testUser2").getResult().getKey(), "vtag4");

        assertTrue(decisionService.setForcedVariation(experiment1, "testUser1", null));
        assertTrue(decisionService.setForcedVariation(experiment1, "testUser2", null));

        assertTrue(decisionService.setForcedVariation(experiment2, "testUser1", null));
        assertTrue(decisionService.setForcedVariation(experiment2, "testUser2", null));

        assertNull(decisionService.getForcedVariation(experiment1, "testUser1").getResult());
        assertNull(decisionService.getForcedVariation(experiment1, "testUser2").getResult());

        assertNull(decisionService.getForcedVariation(experiment2, "testUser1").getResult());
        assertNull(decisionService.getForcedVariation(experiment2, "testUser2").getResult());
    }

    @Test
    public void setForcedVariationMultipleUsers() {
        Experiment experiment1 = validProjectConfig.getExperimentKeyMapping().get("etag1");
        Experiment experiment2 = validProjectConfig.getExperimentKeyMapping().get("etag2");

        assertTrue(decisionService.setForcedVariation(experiment1, "testUser1", "vtag1"));
        assertTrue(decisionService.setForcedVariation(experiment1, "testUser2", "vtag1"));
        assertTrue(decisionService.setForcedVariation(experiment1, "testUser3", "vtag1"));
        assertTrue(decisionService.setForcedVariation(experiment1, "testUser4", "vtag1"));

        assertEquals(decisionService.getForcedVariation(experiment1, "testUser1").getResult().getKey(), "vtag1");
        assertEquals(decisionService.getForcedVariation(experiment1, "testUser2").getResult().getKey(), "vtag1");
        assertEquals(decisionService.getForcedVariation(experiment1, "testUser3").getResult().getKey(), "vtag1");
        assertEquals(decisionService.getForcedVariation(experiment1, "testUser4").getResult().getKey(), "vtag1");

        assertTrue(decisionService.setForcedVariation(experiment1, "testUser1", null));
        assertTrue(decisionService.setForcedVariation(experiment1, "testUser2", null));
        assertTrue(decisionService.setForcedVariation(experiment1, "testUser3", null));
        assertTrue(decisionService.setForcedVariation(experiment1, "testUser4", null));

        assertNull(decisionService.getForcedVariation(experiment1, "testUser1").getResult());
        assertNull(decisionService.getForcedVariation(experiment1, "testUser2").getResult());

        assertNull(decisionService.getForcedVariation(experiment2, "testUser1").getResult());
        assertNull(decisionService.getForcedVariation(experiment2, "testUser2").getResult());
    }

    @Test
    public void getVariationForFeatureReturnHoldoutDecisionForGlobalHoldout() {
        ProjectConfig holdoutProjectConfig = generateValidProjectConfigV4_holdout();
        
        Bucketer mockBucketer = new Bucketer();
        
        DecisionService decisionService = new DecisionService(mockBucketer, mockErrorHandler, null, mockCmabService);
        
        Map<String, Object> attributes = new HashMap<>();
        attributes.put("$opt_bucketing_id", "ppid160000");
        FeatureDecision featureDecision = decisionService.getVariationForFeature(
            FEATURE_FLAG_BOOLEAN_FEATURE,
            optimizely.createUserContext("user123", attributes),
            holdoutProjectConfig
        ).getResult();

        assertEquals(HOLDOUT_BASIC_HOLDOUT, featureDecision.experiment);
        assertEquals(VARIATION_HOLDOUT_VARIATION_OFF, featureDecision.variation);
        assertEquals(FeatureDecision.DecisionSource.HOLDOUT, featureDecision.decisionSource);
        
        logbackVerifier.expectMessage(Level.INFO, "User (user123) is in variation (ho_off_key) of holdout (basic_holdout).");
    }


    @Test
    public void userMeetsHoldoutAudienceConditions() {
        ProjectConfig holdoutProjectConfig = generateValidProjectConfigV4_holdout();

        Bucketer mockBucketer = new Bucketer();

        DecisionService decisionService = new DecisionService(mockBucketer, mockErrorHandler, null, mockCmabService);

        Map<String, Object> attributes = new HashMap<>();
        attributes.put("$opt_bucketing_id", "ppid543400");
        attributes.put("booleanKey", true);
        attributes.put("integerKey", 1);
        
        FeatureDecision featureDecision = decisionService.getVariationForFeature(
                FEATURE_FLAG_BOOLEAN_FEATURE,
                optimizely.createUserContext("user123", attributes),
                holdoutProjectConfig
        ).getResult();

        assertEquals(HOLDOUT_TYPEDAUDIENCE_HOLDOUT, featureDecision.experiment);
        assertEquals(VARIATION_HOLDOUT_VARIATION_OFF, featureDecision.variation);
        assertEquals(FeatureDecision.DecisionSource.HOLDOUT, featureDecision.decisionSource);

        logbackVerifier.expectMessage(Level.INFO, "User (user123) is in variation (ho_off_key) of holdout (typed_audience_holdout).");
    }
    
    /**
     * Verify that whitelisted variations take precedence over CMAB service decisions
     * in CMAB experiments.
     */
    @Test
    public void getVariationCmabExperimentWhitelistedPrecedesCmabService() {
        // Create a CMAB experiment with whitelisting
        Experiment cmabExperiment = createMockCmabExperiment();
        Variation whitelistedVariation = cmabExperiment.getVariations().get(0);
        
        // Setup whitelisting for the test user
        Map<String, String> userIdToVariationKeyMap = new HashMap<>();
        userIdToVariationKeyMap.put(whitelistedUserId, whitelistedVariation.getKey());
        
        // Create mock Cmab object
        Cmab mockCmab = mock(Cmab.class);
        
        // Create experiment with whitelisting and CMAB config
        Experiment experimentWithWhitelisting = new Experiment(
            cmabExperiment.getId(),
            cmabExperiment.getKey(),
            cmabExperiment.getStatus(),
            cmabExperiment.getLayerId(),
            cmabExperiment.getAudienceIds(),
            cmabExperiment.getAudienceConditions(),
            cmabExperiment.getVariations(),
            userIdToVariationKeyMap,
            cmabExperiment.getTrafficAllocation(),
            mockCmab // This makes it a CMAB experiment
        );
        
        // Mock CmabService.getDecision to return a different variation (should be ignored)
        // Note: We don't need to mock anything since the user is whitelisted
        
        // Call getVariation
        DecisionResponse<Variation> result = decisionService.getVariation(
            experimentWithWhitelisting,
            optimizely.createUserContext(whitelistedUserId, Collections.emptyMap()),
            v4ProjectConfig
        );
        
        // Verify whitelisted variation is returned
        assertEquals(whitelistedVariation, result.getResult());

        // Verify CmabService was never called since user is whitelisted
        verify(mockCmabService, never()).getDecision(any(), any(), any(), any());
        
        // Verify appropriate logging
        logbackVerifier.expectMessage(Level.INFO, 
            "User \"" + whitelistedUserId + "\" is forced in variation \"" + 
            whitelistedVariation.getKey() + "\".");
    }

    /**
     * Verify that forced variations take precedence over CMAB service decisions
     * in CMAB experiments.
     */
    @Test
    public void getVariationCmabExperimentForcedPrecedesCmabService() {
        // Create a CMAB experiment
        Experiment cmabExperiment = createMockCmabExperiment();
        Variation forcedVariation = cmabExperiment.getVariations().get(0);
        Variation cmabServiceVariation = cmabExperiment.getVariations().get(1);
        
        // Create mock Cmab object
        Cmab mockCmab = mock(Cmab.class);
        
        // Create experiment with CMAB config (no whitelisting)
        Experiment experiment = new Experiment(
            cmabExperiment.getId(),
            cmabExperiment.getKey(),
            cmabExperiment.getStatus(),
            cmabExperiment.getLayerId(),
            cmabExperiment.getAudienceIds(),
            cmabExperiment.getAudienceConditions(),
            cmabExperiment.getVariations(),
            Collections.emptyMap(), // No whitelisting
            cmabExperiment.getTrafficAllocation(),
            mockCmab // This makes it a CMAB experiment
        );
        
        // Set forced variation for the user
        decisionService.setForcedVariation(experiment, genericUserId, forcedVariation.getKey());
        
        // Mock CmabService.getDecision to return a different variation (should be ignored)
        CmabDecision mockCmabDecision = mock(CmabDecision.class);
        when(mockCmabDecision.getVariationId()).thenReturn(cmabServiceVariation.getId());
        when(mockCmabService.getDecision(any(), any(), any(), any()))
            .thenReturn(mockCmabDecision);
        
        // Call getVariation
        DecisionResponse<Variation> result = decisionService.getVariation(
            experiment,
            optimizely.createUserContext(genericUserId, Collections.emptyMap()),
            v4ProjectConfig
        );
        
        // Verify forced variation is returned (not CMAB service result)
        assertEquals(forcedVariation, result.getResult());
        
        // Verify CmabService was never called since user has forced variation
        verify(mockCmabService, never()).getDecision(any(), any(), any(), any());
    }

    /**
     * Verify that getVariation handles CMAB service errors gracefully
     * and falls back appropriately when CmabService throws an exception.
     */
    @Test
    public void getVariationCmabExperimentServiceError() {
        // Create a CMAB experiment
        Experiment cmabExperiment = createMockCmabExperiment();
        
        // Create mock Cmab object
        Cmab mockCmab = mock(Cmab.class);
        when(mockCmab.getTrafficAllocation()).thenReturn(10000); 
        
        // Create experiment with CMAB config (no whitelisting, no forced variations)
        Experiment experiment = new Experiment(
            cmabExperiment.getId(),
            cmabExperiment.getKey(),
            cmabExperiment.getStatus(),
            cmabExperiment.getLayerId(),
                       cmabExperiment.getAudienceIds(),
            cmabExperiment.getAudienceConditions(),
            cmabExperiment.getVariations(),
            Collections.emptyMap(), // No whitelisting
            cmabExperiment.getTrafficAllocation(),
            mockCmab // This makes it a CMAB experiment
        );
        
        // Bucketer bucketer = new Bucketer();
        Bucketer mockBucketer = mock(Bucketer.class);
        Variation bucketedVariation = new Variation("$", "$");
        when(mockBucketer.bucket(any(Experiment.class), anyString(), any(ProjectConfig.class), any(DecisionPath.class)))
            .thenReturn(DecisionResponse.responseNoReasons(bucketedVariation));
        DecisionService decisionServiceWithMockCmabService = new DecisionService(
            mockBucketer,
            mockErrorHandler, 
            null, 
            mockCmabService
        );
        
        // Mock CmabService.getDecision to throw an exception
        RuntimeException cmabException = new RuntimeException("CMAB service unavailable");
        when(mockCmabService.getDecision(any(), any(), any(), any()))
            .thenThrow(cmabException);
        
        // Call getVariation
        DecisionResponse<Variation> result = decisionServiceWithMockCmabService.getVariation(
            experiment,
            optimizely.createUserContext(genericUserId, Collections.emptyMap()),
            v4ProjectConfig
        );
        
        // Verify that the method handles the error gracefully
        // The result depends on whether the real bucketer allocates the user to CMAB traffic or not
        // If user is not in CMAB traffic: result should be null
        // If user is in CMAB traffic but CMAB service fails: result should be null
        assertNull(result.getResult());
        
        // Verify that the error is not propagated (no exception thrown)
        assertTrue(result.isError());
        
        // Assert that CmabService.getDecision was called exactly once
        verify(mockCmabService, times(1)).getDecision(any(), any(), any(), any());
    }

    /**
     * Verify that getVariation returns the variation from CMAB service
     * when user is bucketed into CMAB traffic and service returns a valid decision.
     */
    @Test
    public void getVariationCmabExperimentServiceSuccess() {
        // Use an existing experiment from v4ProjectConfig and modify it to be CMAB
        Experiment baseExperiment = v4ProjectConfig.getExperiments().get(0);
        Variation expectedVariation = baseExperiment.getVariations().get(0);
        
        // Create mock Cmab object
        Cmab mockCmab = mock(Cmab.class);
        when(mockCmab.getTrafficAllocation()).thenReturn(10000); // 100% allocation
        
        // Create CMAB experiment using existing experiment structure
        Experiment cmabExperiment = new Experiment(
            baseExperiment.getId(),
            baseExperiment.getKey(),
            baseExperiment.getStatus(),
            baseExperiment.getLayerId(),
            baseExperiment.getAudienceIds(),
            baseExperiment.getAudienceConditions(),
            baseExperiment.getVariations(),
            Collections.emptyMap(), // No whitelisting
            baseExperiment.getTrafficAllocation(),
            mockCmab // This makes it a CMAB experiment
        );
        
        // Mock bucketer to return a variation (user is in CMAB traffic)
        Variation bucketedVariation = new Variation("$", "$");
        Bucketer mockBucketer = mock(Bucketer.class);
        when(mockBucketer.bucket(any(Experiment.class), anyString(), any(ProjectConfig.class), eq(DecisionPath.WITH_CMAB)))
            .thenReturn(DecisionResponse.responseNoReasons(bucketedVariation));
        
        DecisionService decisionServiceWithMockCmabService = new DecisionService(
            mockBucketer,
            mockErrorHandler, 
            null, 
            mockCmabService
        );
        
        // Mock CmabService.getDecision to return the expected variation ID
        CmabDecision mockCmabDecision = mock(CmabDecision.class);
        when(mockCmabDecision.getVariationId()).thenReturn(expectedVariation.getId());
        when(mockCmabService.getDecision(any(), any(), any(), any()))
            .thenReturn(mockCmabDecision);
        
        // Call getVariation
        DecisionResponse<Variation> result = decisionServiceWithMockCmabService.getVariation(
            cmabExperiment,
            optimizely.createUserContext(genericUserId, Collections.emptyMap()),
            v4ProjectConfig
        );
        
        // Verify that CMAB service decision is returned
        assertNotNull("Result should not be null", result.getResult());
        assertEquals(expectedVariation, result.getResult());
        
        // Verify that the result is not an error
        assertFalse(result.isError());
        
        // Verify CmabService.getDecision was called
        verify(mockCmabService, times(1)).getDecision(any(), any(), any(), any());
        
        // Verify that the correct parameters were passed to CMAB service
        verify(mockCmabService).getDecision(
            eq(v4ProjectConfig),
            any(OptimizelyUserContext.class),
            eq(cmabExperiment.getId()),
            any(List.class)
        );
    }

    /**
     * Verify that getVariation returns null when user is not bucketed into CMAB traffic
     * by mocking the bucketer to return null for CMAB allocation.
     */
    @Test
    public void getVariationCmabExperimentUserNotInTrafficAllocation() {
        // Create a CMAB experiment
        Experiment cmabExperiment = createMockCmabExperiment();
        
        // Create mock Cmab object
        Cmab mockCmab = mock(Cmab.class);
        when(mockCmab.getTrafficAllocation()).thenReturn(5000);
        
        // Create experiment with CMAB config (no whitelisting, no forced variations)
        Experiment experiment = new Experiment(
            cmabExperiment.getId(),
            cmabExperiment.getKey(),
            cmabExperiment.getStatus(),
            cmabExperiment.getLayerId(),
            cmabExperiment.getAudienceIds(),
            cmabExperiment.getAudienceConditions(),
            cmabExperiment.getVariations(),
            Collections.emptyMap(), // No whitelisting
            cmabExperiment.getTrafficAllocation(),
            mockCmab // This makes it a CMAB experiment
        );
        
        // Mock bucketer to return null for CMAB allocation (user not in CMAB traffic)
        Bucketer mockBucketer = mock(Bucketer.class);
        when(mockBucketer.bucket(any(Experiment.class), anyString(), any(ProjectConfig.class), any(DecisionPath.class)))
            .thenReturn(DecisionResponse.nullNoReasons());
        
        DecisionService decisionServiceWithMockCmabService = new DecisionService(
            mockBucketer,
            mockErrorHandler, 
            null, 
            mockCmabService
        );
        
        // Call getVariation
        DecisionResponse<Variation> result = decisionServiceWithMockCmabService.getVariation(
            experiment,
            optimizely.createUserContext(genericUserId, Collections.emptyMap()),
            v4ProjectConfig
        );
        
        // Verify that no variation is returned (user not in CMAB traffic)
        assertNull(result.getResult());
        
        // Verify that the result is not an error
        assertFalse(result.isError());
        
        // Assert that CmabService.getDecision was never called (user not in CMAB traffic)
        verify(mockCmabService, never()).getDecision(any(), any(), any(), any());
        
        // Verify that bucketer was called for CMAB allocation
        verify(mockBucketer, times(1)).bucket(any(Experiment.class), anyString(), any(ProjectConfig.class), any(DecisionPath.class));
    }

    private static final String REGION_CMAB_EXPERIMENT_KEY = "exp_with_region_cmab";
    private static final String NON_REGION_CMAB_EXPERIMENT_KEY = "exp_with_cmab_only";
    private static final String REGION_CMAB_FEATURE_KEY = "region_cmab_feature";

    private ProjectConfig regionCmabProjectConfig(String region) throws Exception {
        String datafile = Resources.toString(Resources.getResource("config/cmab-region-config.json"), Charsets.UTF_8)
            .replace("\"region\": \"EU\"", "\"region\": \"" + region + "\"");
        ProjectConfig config = new DatafileProjectConfig.Builder().withDatafile(datafile).build();
        assertEquals(region, config.getRegion());
        return config;
    }

    private static String unsupportedRegionMessage(String experimentKey, String region) {
        return String.format("CMAB experiment \"%s\" is not supported in region \"%s\". Skipping CMAB decision.",
            experimentKey, region);
    }

    private static boolean hasUnsupportedRegionReason(DecisionReasons reasons) {
        for (String reason : reasons.toReport()) {
            if (reason.contains("is not supported in region")) {
                return true;
            }
        }
        return false;
    }

    @Test
    public void getVariationRegionCmabUnsupportedRegionSkipsCmabService() throws Exception {
        ProjectConfig config = regionCmabProjectConfig("AP");
        Experiment experiment = config.getExperimentKeyMapping().get(REGION_CMAB_EXPERIMENT_KEY);
        DecisionService decisionService = new DecisionService(new Bucketer(), mockErrorHandler, null, mockCmabService);

        DecisionResponse<Variation> result = decisionService.getVariation(
            experiment,
            optimizely.createUserContext(genericUserId, Collections.emptyMap()),
            config
        );

        String expectedMessage = unsupportedRegionMessage(REGION_CMAB_EXPERIMENT_KEY, "AP");
        assertNull(result.getResult());
        assertFalse(result.isError());
        assertNull(result.getCmabUuid());
        assertTrue(result.getReasons().toReport().contains(expectedMessage));
        verify(mockCmabService, never()).getDecision(any(), any(), any(), any());
        logbackVerifier.expectMessage(Level.ERROR, expectedMessage);
    }

    @Test
    public void getVariationRegionCmabEmptyRegionSkipsCmabService() throws Exception {
        ProjectConfig config = regionCmabProjectConfig("");
        Experiment experiment = config.getExperimentKeyMapping().get(REGION_CMAB_EXPERIMENT_KEY);
        DecisionService decisionService = new DecisionService(new Bucketer(), mockErrorHandler, null, mockCmabService);

        DecisionResponse<Variation> result = decisionService.getVariation(
            experiment,
            optimizely.createUserContext(genericUserId, Collections.emptyMap()),
            config
        );

        assertNull(result.getResult());
        assertFalse(result.isError());
        assertTrue(result.getReasons().toReport().contains(unsupportedRegionMessage(REGION_CMAB_EXPERIMENT_KEY, "")));
        verify(mockCmabService, never()).getDecision(any(), any(), any(), any());
    }

    private void assertRegionCmabCallsCmabServiceInRegion(String region) throws Exception {
        ProjectConfig config = regionCmabProjectConfig(region);
        Experiment experiment = config.getExperimentKeyMapping().get(REGION_CMAB_EXPERIMENT_KEY);
        Variation expectedVariation = experiment.getVariationKeyToVariationMap().get("region_cmab_variation_b");
        when(mockCmabService.getDecision(eq(config), any(OptimizelyUserContext.class), eq(experiment.getId()), any(List.class)))
            .thenReturn(new CmabDecision(expectedVariation.getId(), "region-cmab-uuid"));
        DecisionService decisionService = new DecisionService(new Bucketer(), mockErrorHandler, null, mockCmabService);

        DecisionResponse<Variation> result = decisionService.getVariation(
            experiment,
            optimizely.createUserContext(genericUserId, Collections.emptyMap()),
            config
        );

        assertEquals(expectedVariation, result.getResult());
        assertFalse(result.isError());
        assertEquals("region-cmab-uuid", result.getCmabUuid());
        assertFalse(hasUnsupportedRegionReason(result.getReasons()));
        verify(mockCmabService, times(1))
            .getDecision(eq(config), any(OptimizelyUserContext.class), eq(experiment.getId()), any(List.class));
    }

    @Test
    public void getVariationRegionCmabEuRegionCallsCmabService() throws Exception {
        assertRegionCmabCallsCmabServiceInRegion("EU");
    }

    @Test
    public void getVariationRegionCmabLowercaseEuRegionCallsCmabService() throws Exception {
        assertRegionCmabCallsCmabServiceInRegion("eu");
    }

    @Test
    public void getVariationRegionCmabUsRegionCallsCmabService() throws Exception {
        assertRegionCmabCallsCmabServiceInRegion("US");
    }

    @Test
    public void getVariationNonRegionCmabUnsupportedRegionStillCallsCmabService() throws Exception {
        ProjectConfig config = regionCmabProjectConfig("AP");
        Experiment experiment = config.getExperimentKeyMapping().get(NON_REGION_CMAB_EXPERIMENT_KEY);
        Variation expectedVariation = experiment.getVariations().get(0);
        when(mockCmabService.getDecision(eq(config), any(OptimizelyUserContext.class), eq(experiment.getId()), any(List.class)))
            .thenReturn(new CmabDecision(expectedVariation.getId(), "cmab-uuid"));
        DecisionService decisionService = new DecisionService(new Bucketer(), mockErrorHandler, null, mockCmabService);

        DecisionResponse<Variation> result = decisionService.getVariation(
            experiment,
            optimizely.createUserContext(genericUserId, Collections.<String, Object>singletonMap("gender", "f")),
            config
        );

        assertEquals(expectedVariation, result.getResult());
        assertFalse(result.isError());
        assertEquals("cmab-uuid", result.getCmabUuid());
        assertFalse(hasUnsupportedRegionReason(result.getReasons()));
        verify(mockCmabService, times(1))
            .getDecision(eq(config), any(OptimizelyUserContext.class), eq(experiment.getId()), any(List.class));
    }

    @Test
    public void getVariationRegionCmabUnsupportedRegionNotReportedWhenUserNotInCmabTraffic() throws Exception {
        ProjectConfig config = regionCmabProjectConfig("AP");
        Experiment experiment = config.getExperimentKeyMapping().get(REGION_CMAB_EXPERIMENT_KEY);
        Bucketer mockBucketer = mock(Bucketer.class);
        when(mockBucketer.bucket(any(Experiment.class), anyString(), any(ProjectConfig.class), any(DecisionPath.class)))
            .thenReturn(DecisionResponse.nullNoReasons());
        DecisionService decisionService = new DecisionService(mockBucketer, mockErrorHandler, null, mockCmabService);

        DecisionResponse<Variation> result = decisionService.getVariation(
            experiment,
            optimizely.createUserContext(genericUserId, Collections.emptyMap()),
            config
        );

        assertNull(result.getResult());
        assertFalse(result.isError());
        assertFalse(hasUnsupportedRegionReason(result.getReasons()));
        verify(mockCmabService, never()).getDecision(any(), any(), any(), any());
    }

    @Test
    public void getVariationRegionCmabForcedVariationPrecedesUnsupportedRegionCheck() throws Exception {
        ProjectConfig config = regionCmabProjectConfig("AP");
        Experiment experiment = config.getExperimentKeyMapping().get(REGION_CMAB_EXPERIMENT_KEY);
        Variation forcedVariation = experiment.getVariationKeyToVariationMap().get("region_cmab_variation_a");
        DecisionService decisionService = new DecisionService(new Bucketer(), mockErrorHandler, null, mockCmabService);
        assertTrue(decisionService.setForcedVariation(experiment, genericUserId, forcedVariation.getKey()));

        DecisionResponse<Variation> result = decisionService.getVariation(
            experiment,
            optimizely.createUserContext(genericUserId, Collections.emptyMap()),
            config
        );

        assertEquals(forcedVariation, result.getResult());
        assertFalse(result.isError());
        assertFalse(hasUnsupportedRegionReason(result.getReasons()));
        verify(mockCmabService, never()).getDecision(any(), any(), any(), any());
    }

    @Test
    public void getVariationForFeatureFallsThroughToNextRuleWhenRegionCmabRegionUnsupported() throws Exception {
        ProjectConfig config = regionCmabProjectConfig("AP");
        Experiment regionCmabExperiment = config.getExperimentKeyMapping().get(REGION_CMAB_EXPERIMENT_KEY);
        Experiment nextRule = config.getExperimentKeyMapping().get(NON_REGION_CMAB_EXPERIMENT_KEY);
        Variation expectedVariation = nextRule.getVariations().get(0);
        when(mockCmabService.getDecision(eq(config), any(OptimizelyUserContext.class), eq(nextRule.getId()), any(List.class)))
            .thenReturn(new CmabDecision(expectedVariation.getId(), "next-rule-uuid"));
        DecisionService decisionService = new DecisionService(new Bucketer(), mockErrorHandler, null, mockCmabService);

        DecisionResponse<FeatureDecision> response = decisionService.getVariationForFeature(
            config.getFeatureKeyMapping().get(REGION_CMAB_FEATURE_KEY),
            optimizely.createUserContext(genericUserId, Collections.<String, Object>singletonMap("gender", "f")),
            config
        );

        FeatureDecision featureDecision = response.getResult();
        assertFalse(response.isError());
        assertEquals(nextRule.getKey(), featureDecision.experiment.getKey());
        assertEquals(expectedVariation, featureDecision.variation);
        assertEquals(FeatureDecision.DecisionSource.FEATURE_TEST, featureDecision.decisionSource);
        assertEquals("next-rule-uuid", response.getCmabUuid());
        assertTrue(response.getReasons().toReport()
            .contains(unsupportedRegionMessage(REGION_CMAB_EXPERIMENT_KEY, "AP")));
        verify(mockCmabService, never())
            .getDecision(any(ProjectConfig.class), any(OptimizelyUserContext.class), eq(regionCmabExperiment.getId()), any(List.class));
        verify(mockCmabService, times(1))
            .getDecision(eq(config), any(OptimizelyUserContext.class), eq(nextRule.getId()), any(List.class));
    }

    @Test
    public void getVariationsForFeatureListFallsThroughToRolloutWhenRegionCmabRegionUnsupported() throws Exception {
        ProjectConfig config = regionCmabProjectConfig("AP");
        DecisionService decisionService = new DecisionService(new Bucketer(), mockErrorHandler, null, mockCmabService);

        List<DecisionResponse<FeatureDecision>> responses = decisionService.getVariationsForFeatureList(
            Collections.singletonList(config.getFeatureKeyMapping().get(REGION_CMAB_FEATURE_KEY)),
            optimizely.createUserContext(genericUserId, Collections.emptyMap()),
            config,
            Collections.emptyList()
        );

        assertEquals(1, responses.size());
        DecisionResponse<FeatureDecision> response = responses.get(0);
        FeatureDecision featureDecision = response.getResult();
        assertFalse(response.isError());
        assertEquals(FeatureDecision.DecisionSource.ROLLOUT, featureDecision.decisionSource);
        assertEquals("region_cmab_everyone_else_rule", featureDecision.experiment.getKey());
        assertEquals("region_cmab_rollout_variation", featureDecision.variation.getKey());
        assertTrue(response.getReasons().toReport()
            .contains(unsupportedRegionMessage(REGION_CMAB_EXPERIMENT_KEY, "AP")));
        verify(mockCmabService, never()).getDecision(any(), any(), any(), any());
    }

    @Test
    public void getVariationForFeatureUsesRegionCmabRuleInSupportedRegion() throws Exception {
        ProjectConfig config = regionCmabProjectConfig("EU");
        Experiment regionCmabExperiment = config.getExperimentKeyMapping().get(REGION_CMAB_EXPERIMENT_KEY);
        Variation expectedVariation = regionCmabExperiment.getVariationKeyToVariationMap().get("region_cmab_variation_a");
        when(mockCmabService.getDecision(eq(config), any(OptimizelyUserContext.class), eq(regionCmabExperiment.getId()), any(List.class)))
            .thenReturn(new CmabDecision(expectedVariation.getId(), "region-rule-uuid"));
        DecisionService decisionService = new DecisionService(new Bucketer(), mockErrorHandler, null, mockCmabService);

        DecisionResponse<FeatureDecision> response = decisionService.getVariationForFeature(
            config.getFeatureKeyMapping().get(REGION_CMAB_FEATURE_KEY),
            optimizely.createUserContext(genericUserId, Collections.emptyMap()),
            config
        );

        FeatureDecision featureDecision = response.getResult();
        assertFalse(response.isError());
        assertEquals(REGION_CMAB_EXPERIMENT_KEY, featureDecision.experiment.getKey());
        assertEquals(expectedVariation, featureDecision.variation);
        assertEquals(FeatureDecision.DecisionSource.FEATURE_TEST, featureDecision.decisionSource);
        assertEquals("region-rule-uuid", response.getCmabUuid());
        assertFalse(hasUnsupportedRegionReason(response.getReasons()));
    }

    // Custom client that implements only the non-regional fetchDecision.
    private static class NonRegionalCmabClient implements CmabClient {
        private final String variationId;
        private final List<String> fetchedRuleIds = new ArrayList<>();

        NonRegionalCmabClient(String variationId) {
            this.variationId = variationId;
        }

        @Override
        public String fetchDecision(String ruleId, String userId, Map<String, Object> attributes, String cmabUuid) {
            fetchedRuleIds.add(ruleId);
            return variationId;
        }
    }

    @SuppressWarnings("unchecked")
    private static Cache<CmabCacheValue> mockCmabCache() {
        return mock(Cache.class);
    }

    private static String regionNotSupportedMessage(String experimentKey) {
        return String.format("CMAB client does not support region-specific prediction for experiment \"%s\". Skipping CMAB decision.",
            experimentKey);
    }

    @Test
    public void getVariationRegionCmabSkippedWhenCustomCmabClientLacksRegionSupport() throws Exception {
        ProjectConfig config = regionCmabProjectConfig("EU");
        Experiment experiment = config.getExperimentKeyMapping().get(REGION_CMAB_EXPERIMENT_KEY);
        NonRegionalCmabClient cmabClient = new NonRegionalCmabClient("20389729001");
        Cache<CmabCacheValue> cmabCache = mockCmabCache();
        DecisionService decisionService = new DecisionService(new Bucketer(), mockErrorHandler, null,
            new DefaultCmabService(cmabClient, cmabCache));

        DecisionResponse<Variation> result = decisionService.getVariation(
            experiment,
            optimizely.createUserContext(genericUserId, Collections.emptyMap()),
            config
        );

        String expectedMessage = regionNotSupportedMessage(REGION_CMAB_EXPERIMENT_KEY);
        assertNull(result.getResult());
        assertFalse(result.isError());
        assertNull(result.getCmabUuid());
        assertTrue(result.getReasons().toReport().contains(expectedMessage));
        assertTrue(cmabClient.fetchedRuleIds.isEmpty());
        verify(cmabCache, never()).save(anyString(), any(CmabCacheValue.class));
        logbackVerifier.expectMessage(Level.ERROR, expectedMessage);
    }

    @Test
    public void getVariationRegionCmabSkippedWhenCustomCmabClientLacksRegionSupportAndCacheIgnored() throws Exception {
        ProjectConfig config = regionCmabProjectConfig("EU");
        Experiment experiment = config.getExperimentKeyMapping().get(REGION_CMAB_EXPERIMENT_KEY);
        NonRegionalCmabClient cmabClient = new NonRegionalCmabClient("20389729001");
        Cache<CmabCacheValue> cmabCache = mockCmabCache();
        DecisionService decisionService = new DecisionService(new Bucketer(), mockErrorHandler, null,
            new DefaultCmabService(cmabClient, cmabCache));

        DecisionResponse<Variation> result = decisionService.getVariation(
            experiment,
            optimizely.createUserContext(genericUserId, Collections.emptyMap()),
            config,
            Collections.singletonList(OptimizelyDecideOption.IGNORE_CMAB_CACHE),
            DecisionPath.WITH_CMAB
        );

        assertNull(result.getResult());
        assertFalse(result.isError());
        assertTrue(result.getReasons().toReport().contains(regionNotSupportedMessage(REGION_CMAB_EXPERIMENT_KEY)));
        assertTrue(cmabClient.fetchedRuleIds.isEmpty());
        verify(cmabCache, never()).lookup(anyString());
        verify(cmabCache, never()).save(anyString(), any(CmabCacheValue.class));
    }

    @Test
    public void getVariationNonRegionCmabUsesCustomCmabClientWithoutRegionSupport() throws Exception {
        ProjectConfig config = regionCmabProjectConfig("EU");
        Experiment experiment = config.getExperimentKeyMapping().get(NON_REGION_CMAB_EXPERIMENT_KEY);
        Variation expectedVariation = experiment.getVariations().get(0);
        NonRegionalCmabClient cmabClient = new NonRegionalCmabClient(expectedVariation.getId());
        DecisionService decisionService = new DecisionService(new Bucketer(), mockErrorHandler, null,
            new DefaultCmabService(cmabClient, mockCmabCache()));

        DecisionResponse<Variation> result = decisionService.getVariation(
            experiment,
            optimizely.createUserContext(genericUserId, Collections.<String, Object>singletonMap("gender", "f")),
            config
        );

        assertEquals(expectedVariation, result.getResult());
        assertFalse(result.isError());
        assertNotNull(result.getCmabUuid());
        assertEquals(Collections.singletonList(experiment.getId()), cmabClient.fetchedRuleIds);
        assertFalse(result.getReasons().toReport().contains(regionNotSupportedMessage(NON_REGION_CMAB_EXPERIMENT_KEY)));
    }

    @Test
    public void getVariationForFeatureFallsThroughToNextRuleWhenCustomCmabClientLacksRegionSupport() throws Exception {
        ProjectConfig config = regionCmabProjectConfig("EU");
        Experiment nextRule = config.getExperimentKeyMapping().get(NON_REGION_CMAB_EXPERIMENT_KEY);
        Variation expectedVariation = nextRule.getVariations().get(0);
        NonRegionalCmabClient cmabClient = new NonRegionalCmabClient(expectedVariation.getId());
        DecisionService decisionService = new DecisionService(new Bucketer(), mockErrorHandler, null,
            new DefaultCmabService(cmabClient, mockCmabCache()));

        DecisionResponse<FeatureDecision> response = decisionService.getVariationForFeature(
            config.getFeatureKeyMapping().get(REGION_CMAB_FEATURE_KEY),
            optimizely.createUserContext(genericUserId, Collections.<String, Object>singletonMap("gender", "f")),
            config
        );

        FeatureDecision featureDecision = response.getResult();
        assertFalse(response.isError());
        assertEquals(nextRule.getKey(), featureDecision.experiment.getKey());
        assertEquals(expectedVariation, featureDecision.variation);
        assertEquals(FeatureDecision.DecisionSource.FEATURE_TEST, featureDecision.decisionSource);
        assertNotNull(response.getCmabUuid());
        assertTrue(response.getReasons().toReport().contains(regionNotSupportedMessage(REGION_CMAB_EXPERIMENT_KEY)));
        assertEquals(Collections.singletonList(nextRule.getId()), cmabClient.fetchedRuleIds);
    }

    @Test
    public void getVariationsForFeatureListFallsThroughToRolloutWhenCustomCmabClientLacksRegionSupport() throws Exception {
        ProjectConfig config = regionCmabProjectConfig("EU");
        NonRegionalCmabClient cmabClient = new NonRegionalCmabClient("20389729001");
        Cache<CmabCacheValue> cmabCache = mockCmabCache();
        DecisionService decisionService = new DecisionService(new Bucketer(), mockErrorHandler, null,
            new DefaultCmabService(cmabClient, cmabCache));

        List<DecisionResponse<FeatureDecision>> responses = decisionService.getVariationsForFeatureList(
            Collections.singletonList(config.getFeatureKeyMapping().get(REGION_CMAB_FEATURE_KEY)),
            optimizely.createUserContext(genericUserId, Collections.emptyMap()),
            config,
            Collections.emptyList()
        );

        assertEquals(1, responses.size());
        DecisionResponse<FeatureDecision> response = responses.get(0);
        FeatureDecision featureDecision = response.getResult();
        assertFalse(response.isError());
        assertEquals(FeatureDecision.DecisionSource.ROLLOUT, featureDecision.decisionSource);
        assertEquals("region_cmab_everyone_else_rule", featureDecision.experiment.getKey());
        assertEquals("region_cmab_rollout_variation", featureDecision.variation.getKey());
        assertTrue(response.getReasons().toReport().contains(regionNotSupportedMessage(REGION_CMAB_EXPERIMENT_KEY)));
        assertTrue(cmabClient.fetchedRuleIds.isEmpty());
        verify(cmabCache, never()).save(anyString(), any(CmabCacheValue.class));
    }

    /**
     * Verify that CMAB experiments do NOT save bucketing decisions to user profile.
     * CMAB decisions are dynamic and should not be stored for sticky bucketing.
     */
    @Test
    public void getVariationCmabExperimentDoesNotSaveUserProfile() throws Exception {
        // Create a CMAB experiment
        Experiment cmabExperiment = createMockCmabExperiment();
        Variation variation1 = cmabExperiment.getVariations().get(0);
        
        // Setup user profile service and tracker
        UserProfileService mockUserProfileService = mock(UserProfileService.class);
        when(mockUserProfileService.lookup(genericUserId)).thenReturn(null);
        
        // Setup bucketer to return a variation (pass traffic allocation)
        Bucketer mockBucketer = mock(Bucketer.class);
        when(mockBucketer.bucket(eq(cmabExperiment), anyString(), eq(v4ProjectConfig), any(DecisionPath.class)))
            .thenReturn(DecisionResponse.responseNoReasons(variation1));
        
        // Setup CMAB service to return a decision
        CmabDecision mockCmabDecision = mock(CmabDecision.class);
        when(mockCmabDecision.getVariationId()).thenReturn(variation1.getId());
        when(mockCmabDecision.getCmabUuid()).thenReturn("test-cmab-uuid-123");
        when(mockCmabService.getDecision(any(), any(), any(), any()))
            .thenReturn(mockCmabDecision);
        
        DecisionService decisionServiceWithUPS = new DecisionService(
            mockBucketer,
            mockErrorHandler,
            mockUserProfileService,
            mockCmabService
        );
        
        // Call getVariation with CMAB experiment
        DecisionResponse<Variation> result = decisionServiceWithUPS.getVariation(
            cmabExperiment,
            optimizely.createUserContext(genericUserId, Collections.emptyMap()),
            v4ProjectConfig
        );
        
        // Verify variation and cmab_uuid are returned
        assertEquals(variation1, result.getResult());
        assertEquals("test-cmab-uuid-123", result.getCmabUuid());
        
        // Verify user profile service was NEVER called to save
        verify(mockUserProfileService, never()).save(anyMapOf(String.class, Object.class));
        
        // Verify debug log was called to explain CMAB exclusion
        logbackVerifier.expectMessage(Level.DEBUG,
            "Skipping user profile service for CMAB experiment \"cmab_experiment\". " +
            "CMAB decisions are dynamic and not stored for sticky bucketing.");
    }
    
    /**
     * Verify that standard (non-CMAB) experiments DO save bucketing decisions to user profile.
     * Standard experiments should use sticky bucketing.
     */
    @Test
    public void getVariationStandardExperimentSavesUserProfile() throws Exception {
        final Experiment experiment = noAudienceProjectConfig.getExperiments().get(0);
        final Variation variation = experiment.getVariations().get(0);
        final Decision decision = new Decision(variation.getId());
        
        UserProfileService mockUserProfileService = mock(UserProfileService.class);
        when(mockUserProfileService.lookup(genericUserId)).thenReturn(null);
        
        Bucketer mockBucketer = mock(Bucketer.class);
        when(mockBucketer.bucket(eq(experiment), eq(genericUserId), eq(noAudienceProjectConfig), any(DecisionPath.class)))
            .thenReturn(DecisionResponse.responseNoReasons(variation));
        
        DecisionService decisionServiceWithUPS = new DecisionService(
            mockBucketer,
            mockErrorHandler,
            mockUserProfileService,
            null // No CMAB service for standard experiment
        );
        
        // Call getVariation with standard experiment
        DecisionResponse<Variation> result = decisionServiceWithUPS.getVariation(
            experiment,
            optimizely.createUserContext(genericUserId, Collections.emptyMap()),
            noAudienceProjectConfig
        );
        
        // Verify variation was returned
        assertEquals(variation, result.getResult());
        
        // Verify user profile WAS saved for standard experiment
        UserProfile expectedUserProfile = new UserProfile(genericUserId,
            Collections.singletonMap(experiment.getId(), decision));
        verify(mockUserProfileService, times(1)).save(eq(expectedUserProfile.toMap()));
        
        // Verify appropriate logging
        logbackVerifier.expectMessage(Level.INFO,
            String.format("Saved user profile of user \"%s\".", genericUserId));
    }

    //========= evaluateLocalHoldouts tests =========/

    @Test
    public void evaluateLocalHoldouts_returnsHoldoutDecisionWhenUserBucketed() {
        ProjectConfig localHoldoutConfig = ValidProjectConfigV4.generateValidProjectConfigV4_localHoldout();
        Experiment targetedRule = localHoldoutConfig.getExperimentIdMapping().get("1323241596");

        Bucketer bucketer = new Bucketer();
        DecisionService decisionService = new DecisionService(bucketer, mockErrorHandler, null, mockCmabService);

        DecisionResponse<FeatureDecision> response = decisionService.evaluateLocalHoldouts(
            targetedRule, localHoldoutConfig,
            optimizely.createUserContext("any_user", Collections.<String, Object>emptyMap())
        );

        assertNotNull(response.getResult());
        assertEquals(FeatureDecision.DecisionSource.HOLDOUT, response.getResult().decisionSource);
        assertEquals(ValidProjectConfigV4.HOLDOUT_LOCAL_FOR_BASIC_EXPERIMENT, response.getResult().experiment);
        assertEquals(VARIATION_HOLDOUT_VARIATION_OFF, response.getResult().variation);
    }

    @Test
    public void evaluateLocalHoldouts_returnsNullWhenNoHoldoutsForRule() {
        ProjectConfig localHoldoutConfig = ValidProjectConfigV4.generateValidProjectConfigV4_localHoldout();
        // EXPERIMENT_MULTIVARIATE_EXPERIMENT is not targeted by any local holdout
        Experiment untargetedRule = localHoldoutConfig.getExperimentIdMapping().get("3262035800");

        Bucketer bucketer = new Bucketer();
        DecisionService decisionService = new DecisionService(bucketer, mockErrorHandler, null, mockCmabService);

        DecisionResponse<FeatureDecision> response = decisionService.evaluateLocalHoldouts(
            untargetedRule, localHoldoutConfig,
            optimizely.createUserContext("any_user", Collections.<String, Object>emptyMap())
        );

        assertNull(response.getResult());
    }

    @Test
    public void evaluateLocalHoldouts_returnsNullWhenConfigHasNoHoldouts() {
        ProjectConfig noHoldoutConfig = validProjectConfigV4();
        Experiment rule = noHoldoutConfig.getExperimentIdMapping().get("1323241596");

        Bucketer bucketer = new Bucketer();
        DecisionService decisionService = new DecisionService(bucketer, mockErrorHandler, null, mockCmabService);

        DecisionResponse<FeatureDecision> response = decisionService.evaluateLocalHoldouts(
            rule, noHoldoutConfig,
            optimizely.createUserContext("any_user", Collections.<String, Object>emptyMap())
        );

        assertNull(response.getResult());
    }

    //========= global holdout tests =========/

    /**
     * Global holdout is evaluated at flag level — a user bucketed into a global holdout
     * receives the holdout variation before any rule is evaluated.
     */
    @Test
    public void localHoldout_globalHoldoutEvaluatedAtFlagLevelBeforeRules() {
        ProjectConfig holdoutProjectConfig = generateValidProjectConfigV4_holdout();

        Bucketer mockBucketer = new Bucketer();
        DecisionService decisionService = new DecisionService(mockBucketer, mockErrorHandler, null, mockCmabService);

        // ppid160000 buckets into basic_holdout (global, 5% traffic)
        Map<String, Object> attributes = new HashMap<>();
        attributes.put("$opt_bucketing_id", "ppid160000");
        FeatureDecision featureDecision = decisionService.getVariationForFeature(
            FEATURE_FLAG_BOOLEAN_FEATURE,
            optimizely.createUserContext("user123", attributes),
            holdoutProjectConfig
        ).getResult();

        // Should return global holdout decision — not a regular experiment or rollout decision
        assertEquals(FeatureDecision.DecisionSource.HOLDOUT, featureDecision.decisionSource);
        assertEquals(HOLDOUT_BASIC_HOLDOUT, featureDecision.experiment);
        assertEquals(VARIATION_HOLDOUT_VARIATION_OFF, featureDecision.variation);
    }

    /**
     * Local holdout hit: a user bucketed into a local holdout targeting experiment rule X
     * is excluded from that rule; the hit is recorded and evaluation continues.
     */
    @Test
    public void localHoldout_hitIsRecordedAndEvaluationContinues() {
        // Config has only a local holdout targeting EXPERIMENT_BASIC_EXPERIMENT_ID (100% traffic)
        ProjectConfig localHoldoutConfig = ValidProjectConfigV4.generateValidProjectConfigV4_localHoldout();

        Bucketer mockBucketer = new Bucketer();
        DecisionService decisionService = new DecisionService(mockBucketer, mockErrorHandler, null, mockCmabService);

        // Use FEATURE_FLAG_BASIC_EXPERIMENT_FEATURE which is wired to EXPERIMENT_BASIC_EXPERIMENT_ID
        // 100% traffic local holdout — any user bucketed into the experiment rule hits the holdout
        FeatureDecision featureDecision = decisionService.getVariationForFeature(
            ValidProjectConfigV4.FEATURE_FLAG_BASIC_EXPERIMENT_FEATURE,
            optimizely.createUserContext("any_user", Collections.<String, Object>emptyMap()),
            localHoldoutConfig
        ).getResult();

        assertNotNull(featureDecision);
        assertNull(featureDecision.experiment);
        assertNull(featureDecision.variation);
        assertNull(featureDecision.decisionSource);
        assertEquals(1, featureDecision.holdoutDecisions.size());
        FeatureDecision holdoutDecision = featureDecision.holdoutDecisions.get(0);
        assertEquals(FeatureDecision.DecisionSource.HOLDOUT, holdoutDecision.decisionSource);
        assertEquals(ValidProjectConfigV4.HOLDOUT_LOCAL_FOR_BASIC_EXPERIMENT, holdoutDecision.experiment);
        assertEquals(VARIATION_HOLDOUT_VARIATION_OFF, holdoutDecision.variation);

        logbackVerifier.expectMessage(Level.INFO,
            "User (any_user) is in variation (ho_off_key) of holdout (local_holdout_basic_experiment).");
    }

    private ProjectConfig localHoldoutsProjectConfig() throws Exception {
        String datafile = Resources.toString(Resources.getResource("config/local-holdouts-project-config.json"), Charsets.UTF_8);
        return new DatafileProjectConfig.Builder().withDatafile(datafile).build();
    }

    @Test
    @SuppressWarnings("deprecation")
    public void localHoldout_hitsOnSeveralRules_deprecatedHoldoutDecisionIsFirstHit() throws Exception {
        ProjectConfig config = localHoldoutsProjectConfig();
        DecisionService decisionService = new DecisionService(new Bucketer(), mockErrorHandler, null, mockCmabService);

        FeatureDecision decision = decisionService.getVariationForFeature(
            config.getFeatureKeyMapping().get("lh_flag"),
            optimizely.createUserContext("any_user", Collections.<String, Object>singletonMap("lh", "exp1,exp2")),
            config
        ).getResult();

        assertNotNull(decision);
        assertEquals(FeatureDecision.DecisionSource.ROLLOUT, decision.decisionSource);
        assertEquals("delivery_rule", decision.experiment.getKey());
        assertEquals(2, decision.holdoutDecisions.size());
        assertEquals("lh_exp_rule_1", decision.holdoutDecisions.get(0).experiment.getKey());
        assertEquals("lh_exp_rule_2", decision.holdoutDecisions.get(1).experiment.getKey());
        assertSame(decision.holdoutDecisions.get(0), decision.holdoutDecision);
    }

    @Test
    @SuppressWarnings("deprecation")
    public void localHoldout_hitThenServedByLaterExperimentRule_deprecatedHoldoutDecisionIsFirstHit() throws Exception {
        ProjectConfig config = localHoldoutsProjectConfig();
        DecisionService decisionService = new DecisionService(new Bucketer(), mockErrorHandler, null, mockCmabService);

        FeatureDecision decision = decisionService.getVariationForFeature(
            config.getFeatureKeyMapping().get("lh_flag"),
            optimizely.createUserContext("any_user", Collections.<String, Object>singletonMap("lh", "exp1")),
            config
        ).getResult();

        assertNotNull(decision);
        assertEquals(FeatureDecision.DecisionSource.FEATURE_TEST, decision.decisionSource);
        assertEquals("exp_rule_2", decision.experiment.getKey());
        assertEquals(1, decision.holdoutDecisions.size());
        assertEquals("lh_exp_rule_1", decision.holdoutDecisions.get(0).experiment.getKey());
        assertSame(decision.holdoutDecisions.get(0), decision.holdoutDecision);
    }

    /**
     * Local holdout miss: when a user does not hit the local holdout, they fall through
     * to regular rule evaluation.
     */
    @Test
    public void localHoldout_userNotInLocalHoldoutFallsThroughToRegularRuleEvaluation() {
        // Config has no holdouts at all — user should get a regular experiment decision
        ProjectConfig noHoldoutConfig = validProjectConfigV4();

        Bucketer mockBucketer = new Bucketer();
        DecisionService decisionService = new DecisionService(mockBucketer, mockErrorHandler, null, mockCmabService);

        FeatureDecision featureDecision = decisionService.getVariationForFeature(
            FEATURE_FLAG_MULTI_VARIATE_FEATURE,
            optimizely.createUserContext(genericUserId, Collections.<String, Object>emptyMap()),
            noHoldoutConfig
        ).getResult();

        // No holdouts in config — decision source must not be HOLDOUT
        assertTrue("Without holdouts, decision source should not be HOLDOUT",
            featureDecision == null || featureDecision.decisionSource != FeatureDecision.DecisionSource.HOLDOUT);
    }

    /**
     * Rule specificity: a local holdout targeting rule X does not affect rule Y.
     * getHoldoutsForRule is rule-specific.
     */
    @Test
    public void localHoldout_ruleSpecificityLocalHoldoutDoesNotAffectOtherRules() {
        ProjectConfig localHoldoutConfig = ValidProjectConfigV4.generateValidProjectConfigV4_localHoldout();

        // The local holdout targets EXPERIMENT_BASIC_EXPERIMENT_ID.
        // FEATURE_FLAG_MULTI_VARIATE_FEATURE uses a different experiment — holdout should not apply.
        Bucketer mockBucketer = new Bucketer();
        DecisionService decisionService = new DecisionService(mockBucketer, mockErrorHandler, null, mockCmabService);

        FeatureDecision featureDecision = decisionService.getVariationForFeature(
            FEATURE_FLAG_MULTI_VARIATE_FEATURE,
            optimizely.createUserContext("any_user", Collections.<String, Object>emptyMap()),
            localHoldoutConfig
        ).getResult();

        // The local holdout targets basic_experiment, not multi_variate_feature's experiment
        assertTrue("Local holdout targeting a different rule must not affect this feature",
            featureDecision == null || featureDecision.decisionSource != FeatureDecision.DecisionSource.HOLDOUT);
    }

    /**
     * Forced decision priority (MANDATORY enforcement test):
     * When a forced decision AND a 100% local holdout both target the same rule,
     * the forced decision must win.
     */
    @Test
    public void localHoldout_forcedDecisionTakesPriorityOverLocalHoldout() {
        // Config has a 100% local holdout targeting EXPERIMENT_BASIC_EXPERIMENT_ID
        ProjectConfig localHoldoutConfig = ValidProjectConfigV4.generateValidProjectConfigV4_localHoldout();

        Bucketer mockBucketer = new Bucketer();
        DecisionService decisionService = new DecisionService(mockBucketer, mockErrorHandler, null, mockCmabService);

        // Set a forced decision for the basic experiment rule
        OptimizelyUserContext userContext = optimizely.createUserContext("forced_user", Collections.<String, Object>emptyMap());
        userContext.setForcedDecision(
            new OptimizelyDecisionContext(ValidProjectConfigV4.FEATURE_FLAG_BASIC_EXPERIMENT_FEATURE_KEY,
                ValidProjectConfigV4.EXPERIMENT_BASIC_EXPERIMENT_KEY),
            new OptimizelyForcedDecision("A")
        );

        FeatureDecision featureDecision = decisionService.getVariationForFeature(
            ValidProjectConfigV4.FEATURE_FLAG_BASIC_EXPERIMENT_FEATURE,
            userContext,
            localHoldoutConfig
        ).getResult();

        // Forced decision must win over local holdout
        assertNotNull("Forced decision should produce a result", featureDecision);
        assertNotEquals("Forced decision must NOT return holdout variation",
            FeatureDecision.DecisionSource.HOLDOUT, featureDecision.decisionSource);
    }

    //========= excludeTargetedDeliveries tests =========/

    @Test
    public void excludeTargetedDeliveries_defaultsToFalse() {
        assertFalse(HOLDOUT_BASIC_HOLDOUT.isExcludeTargetedDeliveries());
    }

    @Test
    public void excludeTargetedDeliveries_trueWhenSetOnHoldout() {
        assertTrue(HOLDOUT_GLOBAL_EXCLUDE_TARGETED_DELIVERIES.isExcludeTargetedDeliveries());
    }

    @Test
    public void excludeTargetedDeliveries_globalHoldoutFalse_blocksAllRules() {
        ProjectConfig holdoutConfig = generateValidProjectConfigV4_holdout();

        Bucketer bucketer = new Bucketer();
        DecisionService ds = new DecisionService(bucketer, mockErrorHandler, null, mockCmabService);

        Map<String, Object> attributes = new HashMap<>();
        attributes.put("$opt_bucketing_id", "ppid160000");
        FeatureDecision decision = ds.getVariationForFeature(
            FEATURE_FLAG_BOOLEAN_FEATURE,
            optimizely.createUserContext("user123", attributes),
            holdoutConfig
        ).getResult();

        assertEquals(FeatureDecision.DecisionSource.HOLDOUT, decision.decisionSource);
        assertEquals(HOLDOUT_BASIC_HOLDOUT, decision.experiment);
    }

    @Test
    @SuppressWarnings("deprecation")
    public void excludeTargetedDeliveries_globalHoldoutTrue_skipsExperimentRules() {
        ProjectConfig config = ValidProjectConfigV4.generateValidProjectConfigV4_globalHoldoutExcludeTargetedDeliveries();

        Bucketer bucketer = new Bucketer();
        DecisionService ds = new DecisionService(bucketer, mockErrorHandler, null, mockCmabService);

        FeatureDecision decision = ds.getVariationForFeature(
            ValidProjectConfigV4.FEATURE_FLAG_BASIC_EXPERIMENT_FEATURE,
            optimizely.createUserContext("any_user", Collections.<String, Object>emptyMap()),
            config
        ).getResult();

        assertTrue("With excludeTargetedDeliveries=true and no rollout, variation should be null",
            decision == null || decision.variation == null);
        if (decision != null) {
            assertNotNull("holdoutDecision should be attached", decision.holdoutDecision);
            assertEquals(FeatureDecision.DecisionSource.HOLDOUT, decision.holdoutDecision.decisionSource);
            assertEquals("holdoutDecision should be attached", 1, decision.holdoutDecisions.size());
            assertEquals(FeatureDecision.DecisionSource.HOLDOUT, decision.holdoutDecisions.get(0).decisionSource);
        }
    }

    @Test
    public void excludeTargetedDeliveries_globalHoldoutTrue_allowsDeliveryRules() {
        ProjectConfig config = ValidProjectConfigV4.generateValidProjectConfigV4_globalHoldoutExcludeTargetedDeliveries();

        Bucketer bucketer = new Bucketer();
        DecisionService ds = new DecisionService(bucketer, mockErrorHandler, null, mockCmabService);

        FeatureDecision decision = ds.getVariationForFeature(
            FEATURE_FLAG_SINGLE_VARIABLE_INTEGER,
            optimizely.createUserContext("any_user", Collections.<String, Object>emptyMap()),
            config
        ).getResult();

        assertNotNull(decision);
        assertNotNull(decision.variation);
        assertEquals(FeatureDecision.DecisionSource.ROLLOUT, decision.decisionSource);
    }

    @Test
    @SuppressWarnings("deprecation")
    public void excludeTargetedDeliveries_globalHoldoutTrue_noDeliveryMatch_returnsNullWithHoldoutAttached() {
        ProjectConfig config = ValidProjectConfigV4.generateValidProjectConfigV4_globalHoldoutExcludeTargetedDeliveries();

        Bucketer bucketer = new Bucketer();
        DecisionService ds = new DecisionService(bucketer, mockErrorHandler, null, mockCmabService);

        FeatureDecision decision = ds.getVariationForFeature(
            FEATURE_FLAG_BOOLEAN_FEATURE,
            optimizely.createUserContext("any_user", Collections.<String, Object>emptyMap()),
            config
        ).getResult();

        assertTrue("When excludeTargetedDeliveries=true and no delivery match, variation should be null",
            decision == null || decision.variation == null);
        if (decision != null) {
            assertNotNull("holdoutDecision should be attached", decision.holdoutDecision);
            assertEquals(FeatureDecision.DecisionSource.HOLDOUT, decision.holdoutDecision.decisionSource);
            assertEquals("holdoutDecision should be attached", 1, decision.holdoutDecisions.size());
            assertEquals(FeatureDecision.DecisionSource.HOLDOUT, decision.holdoutDecisions.get(0).decisionSource);
        }
    }

    @Test
    public void excludeTargetedDeliveries_localHoldoutTrue_appliesHoldoutForDeliveryRules() {
        ProjectConfig config = ValidProjectConfigV4.generateValidProjectConfigV4_localHoldoutExcludeTargetedDeliveries();

        Bucketer bucketer = new Bucketer();
        DecisionService ds = new DecisionService(bucketer, mockErrorHandler, null, mockCmabService);

        Experiment deliveryRule = config.getExperimentIdMapping().get("1323241596");

        DecisionResponse<FeatureDecision> response = ds.evaluateLocalHoldouts(
            deliveryRule, config,
            optimizely.createUserContext("any_user", Collections.<String, Object>emptyMap())
        );

        assertNotNull(response.getResult());
        assertEquals(FeatureDecision.DecisionSource.HOLDOUT, response.getResult().decisionSource);
    }

    @Test
    public void excludeTargetedDeliveries_localHoldoutTrue_appliesForExperimentRules() {
        ProjectConfig config = ValidProjectConfigV4.generateValidProjectConfigV4_localHoldoutExcludeTargetedDeliveries();

        Bucketer bucketer = new Bucketer();
        DecisionService ds = new DecisionService(bucketer, mockErrorHandler, null, mockCmabService);

        FeatureDecision decision = ds.getVariationForFeature(
            ValidProjectConfigV4.FEATURE_FLAG_BASIC_EXPERIMENT_FEATURE,
            optimizely.createUserContext("any_user", Collections.<String, Object>emptyMap()),
            config
        ).getResult();

        assertNotNull(decision);
        assertNotEquals(FeatureDecision.DecisionSource.HOLDOUT, decision.decisionSource);
        assertEquals(1, decision.holdoutDecisions.size());
        assertEquals(HOLDOUT_LOCAL_EXCLUDE_TARGETED_DELIVERIES, decision.holdoutDecisions.get(0).experiment);
    }

    @Test
    public void excludeTargetedDeliveries_evaluateLocalHoldouts_falseDoesNotSkipForDeliveryRules() {
        ProjectConfig config = ValidProjectConfigV4.generateValidProjectConfigV4_localHoldout();
        Experiment targetedRule = config.getExperimentIdMapping().get("1323241596");

        Bucketer bucketer = new Bucketer();
        DecisionService ds = new DecisionService(bucketer, mockErrorHandler, null, mockCmabService);

        DecisionResponse<FeatureDecision> response = ds.evaluateLocalHoldouts(
            targetedRule, config,
            optimizely.createUserContext("any_user", Collections.<String, Object>emptyMap())
        );

        assertNotNull(response.getResult());
        assertEquals(FeatureDecision.DecisionSource.HOLDOUT, response.getResult().decisionSource);
    }

    @Test
    public void excludeTargetedDeliveries_forcedDecisionBeatsLocalHoldoutWithExcludeFlag() {
        ProjectConfig config = ValidProjectConfigV4.generateValidProjectConfigV4_localHoldoutExcludeTargetedDeliveries();

        Bucketer bucketer = new Bucketer();
        DecisionService ds = new DecisionService(bucketer, mockErrorHandler, null, mockCmabService);

        OptimizelyUserContext userContext = optimizely.createUserContext("forced_user", Collections.<String, Object>emptyMap());
        userContext.setForcedDecision(
            new OptimizelyDecisionContext(ValidProjectConfigV4.FEATURE_FLAG_BASIC_EXPERIMENT_FEATURE_KEY,
                ValidProjectConfigV4.EXPERIMENT_BASIC_EXPERIMENT_KEY),
            new OptimizelyForcedDecision("A")
        );

        FeatureDecision decision = ds.getVariationForFeature(
            ValidProjectConfigV4.FEATURE_FLAG_BASIC_EXPERIMENT_FEATURE,
            userContext,
            config
        ).getResult();

        assertNotNull(decision);
        assertNotEquals(FeatureDecision.DecisionSource.HOLDOUT, decision.decisionSource);
    }

    //========= local holdout ignores excludeTargetedDeliveries tests =========/

    @Test
    public void localHoldout_ignoresExcludeTargetedDeliveries() {
        ProjectConfig config = ValidProjectConfigV4.generateValidProjectConfigV4_localHoldoutExcludeTargetedDeliveries();

        Bucketer bucketer = new Bucketer();
        DecisionService ds = new DecisionService(bucketer, mockErrorHandler, null, mockCmabService);

        FeatureDecision decision = ds.getVariationForFeature(
            ValidProjectConfigV4.FEATURE_FLAG_BASIC_EXPERIMENT_FEATURE,
            optimizely.createUserContext("any_user", Collections.<String, Object>emptyMap()),
            config
        ).getResult();

        assertNotNull(decision);
        assertNotEquals(FeatureDecision.DecisionSource.HOLDOUT, decision.decisionSource);
        assertEquals(1, decision.holdoutDecisions.size());
        assertEquals(HOLDOUT_LOCAL_EXCLUDE_TARGETED_DELIVERIES, decision.holdoutDecisions.get(0).experiment);
    }

    @Test
    public void globalHoldout_excludeTD_rolloutReturnsNull_returnsNull() {
        ProjectConfig config = ValidProjectConfigV4.generateValidProjectConfigV4_globalHoldoutExcludeTargetedDeliveries();

        Bucketer bucketer = new Bucketer();
        DecisionService ds = new DecisionService(bucketer, mockErrorHandler, null, mockCmabService);

        FeatureDecision decision = ds.getVariationForFeature(
            FEATURE_FLAG_BOOLEAN_FEATURE,
            optimizely.createUserContext("any_user", Collections.<String, Object>emptyMap()),
            config
        ).getResult();

        assertTrue("When excludeTargetedDeliveries=true and rollout returns null, result should be null or have null variation",
            decision == null || decision.variation == null);
        if (decision != null) {
            assertNotEquals(FeatureDecision.DecisionSource.HOLDOUT, decision.decisionSource);
        }
    }

    @Test
    @SuppressWarnings("deprecation")
    public void globalHoldout_excludeTD_holdoutDecisionAttached() {
        ProjectConfig config = ValidProjectConfigV4.generateValidProjectConfigV4_globalHoldoutExcludeTargetedDeliveries();

        Bucketer bucketer = new Bucketer();
        DecisionService ds = new DecisionService(bucketer, mockErrorHandler, null, mockCmabService);

        FeatureDecision decision = ds.getVariationForFeature(
            FEATURE_FLAG_SINGLE_VARIABLE_INTEGER,
            optimizely.createUserContext("any_user", Collections.<String, Object>emptyMap()),
            config
        ).getResult();

        assertNotNull(decision);
        assertEquals(FeatureDecision.DecisionSource.ROLLOUT, decision.decisionSource);
        assertNotNull("holdoutDecision should be attached when user is in holdout with excludeTargetedDeliveries=true",
            decision.holdoutDecision);
        assertEquals(FeatureDecision.DecisionSource.HOLDOUT, decision.holdoutDecision.decisionSource);
        assertEquals(HOLDOUT_GLOBAL_EXCLUDE_TARGETED_DELIVERIES, decision.holdoutDecision.experiment);
        assertEquals("holdoutDecision should be attached when user is in holdout with excludeTargetedDeliveries=true",
            1, decision.holdoutDecisions.size());
        assertEquals(FeatureDecision.DecisionSource.HOLDOUT, decision.holdoutDecisions.get(0).decisionSource);
        assertEquals(HOLDOUT_GLOBAL_EXCLUDE_TARGETED_DELIVERIES, decision.holdoutDecisions.get(0).experiment);
    }

    @Test
    public void globalHoldout_excludeTD_addsDecisionReason() {
        ProjectConfig config = ValidProjectConfigV4.generateValidProjectConfigV4_globalHoldoutExcludeTargetedDeliveries();

        Bucketer bucketer = new Bucketer();
        DecisionService ds = new DecisionService(bucketer, mockErrorHandler, null, mockCmabService);

        DecisionResponse<FeatureDecision> response = ds.getVariationForFeature(
            FEATURE_FLAG_SINGLE_VARIABLE_INTEGER,
            optimizely.createUserContext("any_user", Collections.<String, Object>emptyMap()),
            config
        );

        List<String> reasons = response.getReasons().toReport();
        String expectedReason = String.format(
            "Holdout \"%s\" has excludeTargetedDeliveries enabled, continuing to rollout evaluation.",
            HOLDOUT_GLOBAL_EXCLUDE_TARGETED_DELIVERIES.getKey()
        );
        assertTrue("Reasons should contain excludeTargetedDeliveries bypass message",
            reasons.contains(expectedReason));
    }

    private Experiment createMockCmabExperiment() {
        List<Variation> variations = Arrays.asList(
            new Variation("111151", "variation_1"),
            new Variation("111152", "variation_2")
        );
        
        List<TrafficAllocation> trafficAllocations = Arrays.asList(
            new TrafficAllocation("111151", 5000),
            new TrafficAllocation("111152", 4000)
        );
        
        // Mock CMAB configuration
        Cmab mockCmab = mock(Cmab.class);
        
        return new Experiment(
            "111150",
            "cmab_experiment",
            "Running",
            "111150",
            Collections.emptyList(), // No audience IDs
            null, // No audience conditions
            variations,
            Collections.emptyMap(), // No whitelisting initially
            trafficAllocations,
            mockCmab // This makes it a CMAB experiment
        );
    }
}
