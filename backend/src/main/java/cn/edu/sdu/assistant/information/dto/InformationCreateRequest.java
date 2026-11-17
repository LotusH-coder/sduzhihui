package cn.edu.sdu.assistant.information.dto;

public record InformationCreateRequest(String title, String content, String originalUrl, String category) {
}
