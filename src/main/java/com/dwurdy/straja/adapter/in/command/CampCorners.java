package com.dwurdy.straja.adapter.in.command;

record CampCorners(String min, String max) {
    static CampCorners split(String input) {
        String[] parts = input.strip().split("\\s+");
        if (parts.length == 2) {
            String[] min = parts[0].split(",", -1);
            String[] max = parts[1].split(",", -1);
            if (min.length != 3 || max.length != 3) return null;
            parts = new String[]{min[0], min[1], min[2], max[0], max[1], max[2]};
        }
        if (parts.length != 6) return null;
        try {
            for (String part : parts) Integer.parseInt(part);
        } catch (NumberFormatException invalid) {
            return null;
        }
        return new CampCorners(String.join(",", parts[0], parts[1], parts[2]),
                String.join(",", parts[3], parts[4], parts[5]));
    }
}
