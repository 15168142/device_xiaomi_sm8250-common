/*
 * Copyright (C) 2026 The LineageOS Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.lineageos.settings;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.PackageManager.NameNotFoundException;
import android.content.pm.ResolveInfo;
import android.content.res.Resources;
import android.content.res.TypedArray;
import android.graphics.drawable.Drawable;
import android.os.Bundle;

import androidx.preference.Preference;
import androidx.preference.PreferenceGroup;
import androidx.preference.SwitchPreferenceCompat;

import com.android.settingslib.widget.SettingsBasePreferenceFragment;

import org.lineageos.settings.charge.ChargeActivity;
import org.lineageos.settings.dirac.DiracActivity;
import org.lineageos.settings.display.DcDimmingUtils;
import org.lineageos.settings.hbm.HBMActivity;
import org.lineageos.settings.refreshrate.RefreshActivity;
import org.lineageos.settings.saturation.SaturationActivity;
import org.lineageos.settings.speaker.ClearSpeakerActivity;
import org.lineageos.settings.thermal.ThermalActivity;
import org.lineageos.settings.touchsampling.TouchSamplingUtils;
import org.lineageos.settings.vpp.VppSettingsActivity;

/**
 * Single entry point for the device specific settings, injected once into the Settings' System
 * page instead of injecting every feature separately.
 *
 * <p>Features that are a single toggle are offered inline, everything else links to its own page.
 */
public class XiaomiPartsFragment extends SettingsBasePreferenceFragment {

    private interface ToggleAction {
        void setEnabled(Context context, boolean enabled);
    }

    private static final String SETTINGS_PACKAGE = "com.android.settings";
    private static final String ACTION_INJECT = "org.lineageos.settings.action.XIAOMI_PARTS_SETTINGS";
    private static final String META_CATEGORY = "org.lineageos.settings.category";
    private static final String META_SUMMARY = "org.lineageos.settings.summary";
    private static final String META_ICON = "org.lineageos.settings.icon";
    private static final String META_ICON_TINTABLE = "org.lineageos.settings.icon_tintable";
    private static final String META_ORDER = "org.lineageos.settings.order";

    private SwitchPreferenceCompat mDcDimming;
    private SwitchPreferenceCompat mHtsr;

    @Override
    public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
        setPreferencesFromResource(R.xml.xiaomi_parts, rootKey);

        mDcDimming = bindToggle(DcDimmingUtils.DC_DIMMING_ENABLE_KEY, DcDimmingUtils.isSupported(),
                R.string.dc_dimming_enable_summary_not_supported, DcDimmingUtils::setEnabled);
        mHtsr = bindToggle(TouchSamplingUtils.PREF_HTSR_ENABLE, TouchSamplingUtils.isSupported(),
                R.string.htsr_enable_summary_not_supported, TouchSamplingUtils::setEnabled);

        link("xiaomi_thermal", ThermalActivity.class);
        link("xiaomi_hbm", HBMActivity.class);
        link("xiaomi_saturation", SaturationActivity.class);
        link("xiaomi_refresh", RefreshActivity.class);
        link("xiaomi_vpp", VppSettingsActivity.class);
        link("xiaomi_dirac", DiracActivity.class);
        link("xiaomi_clear_speaker", ClearSpeakerActivity.class);
        link("xiaomi_charge", ChargeActivity.class);

        applySettingsTitle("display_category", "display_settings");
        applySettingsTitle("sound_category", "sound_audio_category_title");

        injectExternalPreferences();
    }

    @Override
    public void onResume() {
        super.onResume();
        // Both can be changed by their Quick Settings tile while we are not the active page
        if (mDcDimming != null) {
            mDcDimming.setChecked(DcDimmingUtils.isEnabled(requireContext()));
        }
        if (mHtsr != null) {
            mHtsr.setChecked(TouchSamplingUtils.isEnabled(requireContext()));
        }
    }

    private SwitchPreferenceCompat bindToggle(String key, boolean supported, int unsupportedSummary,
            ToggleAction action) {
        SwitchPreferenceCompat preference = findPreference(key);
        if (preference == null) {
            return null;
        }
        if (!supported) {
            preference.setSummary(unsupportedSummary);
            preference.setEnabled(false);
            return preference;
        }
        preference.setOnPreferenceChangeListener((p, newValue) -> {
            action.setEnabled(requireContext(), (boolean) newValue);
            return true;
        });
        return preference;
    }

    private void link(String key, Class<? extends Activity> target) {
        Preference preference = findPreference(key);
        if (preference == null) {
            return;
        }
        preference.setOnPreferenceClickListener(p -> {
            startActivity(new Intent(requireContext(), target));
            return true;
        });
    }

    /**
     * Settings owns the localized names of its own pages and categories, reuse them so our
     * categories read exactly like the Settings section they mirror.
     */
    private void applySettingsTitle(String categoryKey, String settingsString) {
        Preference category = findPreference(categoryKey);
        if (category == null) {
            return;
        }
        try {
            Context settings = requireContext().createPackageContext(SETTINGS_PACKAGE, 0);
            int id = settings.getResources().getIdentifier(settingsString, "string",
                    SETTINGS_PACKAGE);
            if (id != 0) {
                category.setTitle(settings.getResources().getString(id));
            }
        } catch (NameNotFoundException e) {
            // Falls back to the title declared in the preference XML
        }
    }

    private void injectExternalPreferences() {
        Context context = requireContext();
        PackageManager pm = context.getPackageManager();
        Intent query = new Intent(ACTION_INJECT);
        int flags = PackageManager.GET_META_DATA | PackageManager.MATCH_SYSTEM_ONLY;

        for (ResolveInfo ri : pm.queryIntentActivities(query, flags)) {
            ActivityInfo ai = ri.activityInfo;
            if (ai == null || !ai.exported) continue;

            Bundle meta = ai.metaData;
            String categoryKey = meta != null ? meta.getString(META_CATEGORY) : null;
            PreferenceGroup target = categoryKey != null ? findPreference(categoryKey) : null;
            if (target == null) target = getPreferenceScreen();

            Preference pref = new Preference(context);
            pref.setKey(ai.packageName + "/" + ai.name);
            pref.setTitle(ri.loadLabel(pm));
            pref.setIntent(new Intent().setClassName(ai.packageName, ai.name));

            if (meta != null) {
                try {
                    Resources appRes = pm.getResourcesForApplication(ai.applicationInfo);
                    int summaryRes = meta.getInt(META_SUMMARY, 0);
                    if (summaryRes != 0) pref.setSummary(appRes.getString(summaryRes));
                    else {
                        String summary = meta.getString(META_SUMMARY);
                        if (summary != null) pref.setSummary(summary);
                    }

                    int iconRes = meta.getInt(META_ICON, 0);
                    if (iconRes != 0) {
                        Drawable icon = appRes.getDrawable(iconRes, context.getTheme());
                        if (icon != null) {
                            if (meta.getBoolean(META_ICON_TINTABLE, false)) {
                                icon = icon.mutate();
                                TypedArray ta = context.obtainStyledAttributes(
                                        new int[]{android.R.attr.colorControlNormal});
                                icon.setTint(ta.getColor(0, 0));
                                ta.recycle();
                            }
                            pref.setIcon(icon);
                        }
                    }
                } catch (NameNotFoundException | Resources.NotFoundException e) {
                    // Skip missing optional metadata resources
                }

                if (meta.containsKey(META_ORDER)) pref.setOrder(meta.getInt(META_ORDER));
            }

            target.addPreference(pref);
        }
    }
}
