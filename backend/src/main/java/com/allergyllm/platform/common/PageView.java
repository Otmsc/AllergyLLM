package com.hnucm.allergy.common;

import java.util.List;

public record PageView<T>(long total, long page, long size, List<T> items) {
}
