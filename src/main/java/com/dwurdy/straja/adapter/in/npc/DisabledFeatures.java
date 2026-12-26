package com.dwurdy.straja.adapter.in.npc;

import com.dwurdy.straja.domain.model.StrajaPolicies;

/**
 * Which desk rows disappear while an admin has their feature turned off.
 *
 * <p>Only rows that start something new are named. Rows that finish what is
 * already running (check-in on parole, reporting for a scheduled operation,
 * answering a bribe) stay, so nobody is left hanging when a feature is turned
 * off in the middle of a shift.
 */
final class DisabledFeatures {
    private DisabledFeatures() {}

    static boolean hides(StrajaPolicies policies, String actionId) {
        return switch (actionId) {
            case "parole-file", "parole-appeal" -> !policies.paroleEnabled;
            case "job-status" -> !policies.jobsEnabled;
            case "trade-offer", "iou-issue" -> !policies.jobsTradeEnabled;
            case "bribe-offer" -> !policies.escapeBribesEnabled;
            case "manhunt-board" -> !policies.manhuntEnabled;
            case "dispatch-board" -> !policies.dispatchEnabled;
            case "army-enlist", "army-plan-instructie", "army-plan-patrula", "army-plan-exercitiu" ->
                    !policies.armyEnabled;
            default -> false;
        };
    }
}
