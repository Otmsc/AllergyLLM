package com.allergyllm.platform.admin.dto;

import java.util.List;

public record ExternalPreviewView(boolean enabled, String provider, String message,
                                  List<ExternalDrugView> candidates) {
}
