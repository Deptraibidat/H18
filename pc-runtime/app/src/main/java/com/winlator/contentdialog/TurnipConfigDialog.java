package com.winlator.contentdialog;

import android.content.Context;
import android.view.View;
import android.widget.CheckBox;
import android.widget.Spinner;

import com.winlator.R;
import com.winlator.core.AppUtils;
import com.winlator.core.DefaultVersion;
import com.winlator.core.EnvVars;
import com.winlator.core.GPUHelper;
import com.winlator.core.GeneralComponents;
import com.winlator.core.KeyValueSet;
import com.winlator.core.StringUtils;

public class TurnipConfigDialog extends ContentDialog {
    public static final GPUHelper.VkPresentMode DEFAULT_PRESENT_MODE = GPUHelper.VkPresentMode.FIFO;
    public static final String DEFAULT_MAX_DEVICE_MEMORY_MB = "2048";

    public TurnipConfigDialog(final View anchor) {
        super(anchor.getContext(), R.layout.turnip_config_dialog);
        Context context = anchor.getContext();
        setIcon(R.drawable.icon_display_settings);
        setTitle("Turnip "+context.getString(R.string.configuration));

        final Spinner sVersion = findViewById(R.id.SVersion);
        final Spinner sMaxDeviceMemory = findViewById(R.id.SMaxDeviceMemory);
        final CheckBox cbDirectRendering = findViewById(R.id.CBDirectRendering);
        final Spinner sPresentMode = findViewById(R.id.SPresentMode);

        KeyValueSet config = new KeyValueSet(anchor.getTag());
        cbDirectRendering.setChecked(config.getBoolean("directRendering", true));
        AppUtils.setSpinnerSelectionFromMemorySize(sMaxDeviceMemory, config.get("maxDeviceMemory", "0"));
        sPresentMode.setSelection(config.getInt("presentMode", DEFAULT_PRESENT_MODE.ordinal()), false);

        String version = config.get("version");
        GeneralComponents.initViews(GeneralComponents.Type.TURNIP, findViewById(R.id.TurnipToolbox), sVersion, version, DefaultVersion.TURNIP);

        setOnConfirmCallback(() -> {
            KeyValueSet newConfig = new KeyValueSet();
            newConfig.put("version", StringUtils.parseNumber(sVersion.getSelectedItem()));
            newConfig.put("maxDeviceMemory", StringUtils.parseMemorySize(sMaxDeviceMemory.getSelectedItem()));
            newConfig.put("directRendering", cbDirectRendering.isChecked() ? "1" : "0");
            newConfig.put("presentMode", sPresentMode.getSelectedItemPosition());
            anchor.setTag(newConfig.toString());
        });
    }

    private static boolean isForceSYSMEM(short modelId) {
        return modelId >= 700 && modelId != 710 && modelId != 720 && modelId != 732 && modelId != 735;
    }

    private static boolean isForceGMEM(short modelId) {
        return modelId == 710 || modelId == 720 || modelId == 732;
    }

    public static void applyEnvVars(short adrenoModelId, KeyValueSet config, EnvVars envVars) {
        KeyValueSet safeConfig = config != null ? config : new KeyValueSet();
        String maxDeviceMemory = safeConfig.get("maxDeviceMemory", "0");
        if (maxDeviceMemory.isEmpty() || maxDeviceMemory.equals("0")) {
            maxDeviceMemory = DEFAULT_MAX_DEVICE_MEMORY_MB;
        }
        envVars.put("TU_OVERRIDE_HEAP_SIZE", maxDeviceMemory);
        if (safeConfig.getBoolean("directRendering", true)) envVars.put("MESA_VK_WSI_NATIVE_MEM_IMPORTED", "1");

        int presentModeIdx = safeConfig.getInt("presentMode", DEFAULT_PRESENT_MODE.ordinal());
        GPUHelper.VkPresentMode[] modes = GPUHelper.VkPresentMode.values();
        if (presentModeIdx < 0 || presentModeIdx >= modes.length) {
            presentModeIdx = DEFAULT_PRESENT_MODE.ordinal();
        }
        String presentMode = modes[presentModeIdx].value();
        envVars.put("MESA_VK_WSI_PRESENT_MODE", presentMode);

        String tuDebug = envVars.get("TU_DEBUG");
        if (isForceSYSMEM(adrenoModelId) && !tuDebug.contains("sysmem")) {
            envVars.put("TU_DEBUG", (!tuDebug.isEmpty() ? tuDebug+"," : "")+"sysmem");
        }
        else if (isForceGMEM(adrenoModelId) && !tuDebug.contains("gmem")) {
            envVars.put("TU_DEBUG", (!tuDebug.isEmpty() ? tuDebug+"," : "")+"gmem");
        }
        tuDebug = envVars.get("TU_DEBUG");
        if (!tuDebug.contains("deck_emu")) {
            envVars.put("TU_DEBUG", (!tuDebug.isEmpty() ? tuDebug+"," : "")+"deck_emu");
        }
    }

    public static void setEnvVars(Context context, KeyValueSet config, EnvVars envVars) {
        applyEnvVars(GPUHelper.getAdrenoModelId(context), config, envVars);
    }
}