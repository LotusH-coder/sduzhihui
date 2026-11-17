package cn.edu.sdu.assistant.experiment.dto;
import cn.edu.sdu.assistant.experiment.entity.*; import java.util.List;
public record ExperimentProjectView(ExperimentProject project, String courseName, List<ExperimentTask> tasks, List<ExperimentDependency> dependencies, List<ExperimentArtifactView> artifacts, Summary summary) {
    public record Summary(int taskTotal, int taskDone, int taskUnconfirmed, int artifactCount, int progress) {}
}
