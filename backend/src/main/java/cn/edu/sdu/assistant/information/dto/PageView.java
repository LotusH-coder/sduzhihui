package cn.edu.sdu.assistant.information.dto;

import java.util.List;

public record PageView<T>(List<T> records, long total, long page, long size) {
}
