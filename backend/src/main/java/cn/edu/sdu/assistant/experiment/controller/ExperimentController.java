package cn.edu.sdu.assistant.experiment.controller;
import cn.edu.sdu.assistant.common.model.ApiResponse; import cn.edu.sdu.assistant.experiment.dto.ExperimentArtifactView; import cn.edu.sdu.assistant.experiment.dto.ExperimentProjectView; import cn.edu.sdu.assistant.experiment.entity.*; import cn.edu.sdu.assistant.experiment.service.ExperimentService; import lombok.RequiredArgsConstructor; import org.springframework.web.bind.annotation.*; import java.util.*;
@RestController @RequestMapping("/experiments") @RequiredArgsConstructor
public class ExperimentController { private final ExperimentService service;
 @GetMapping("/projects") public ApiResponse<List<ExperimentProjectView>> list(){return ApiResponse.ok(service.list());}
 @PostMapping("/projects") public ApiResponse<ExperimentProject> createProject(@RequestBody ExperimentProject p){return ApiResponse.ok(service.createProject(p));}
 @GetMapping("/projects/{id}") public ApiResponse<ExperimentProjectView> project(@PathVariable Long id){return ApiResponse.ok(service.view(id));}
 @PutMapping("/projects/{id}") public ApiResponse<ExperimentProject> updateProject(@PathVariable Long id,@RequestBody ExperimentProject p){return ApiResponse.ok(service.updateProject(id,p));}
 @DeleteMapping("/projects/{id}") public ApiResponse<Void> deleteProject(@PathVariable Long id){service.deleteProject(id);return ApiResponse.ok(null);}
 @PostMapping("/tasks") public ApiResponse<ExperimentTask> createTask(@RequestBody ExperimentTask t){return ApiResponse.ok(service.createTask(t));}
 @PutMapping("/tasks/{id}") public ApiResponse<ExperimentTask> updateTask(@PathVariable Long id,@RequestBody ExperimentTask t){return ApiResponse.ok(service.updateTask(id,t));}
 @DeleteMapping("/tasks/{id}") public ApiResponse<Void> deleteTask(@PathVariable Long id){service.deleteTask(id);return ApiResponse.ok(null);}
 @PutMapping("/tasks/{id}/status") public ApiResponse<ExperimentTask> status(@PathVariable Long id,@RequestBody Map<String,String> body){return ApiResponse.ok(service.updateStatus(id,body.get("status")));}
 @PostMapping("/dependencies") public ApiResponse<ExperimentDependency> dependency(@RequestBody ExperimentDependency d){return ApiResponse.ok(service.addDependency(d));}
 @DeleteMapping("/dependencies/{id}") public ApiResponse<Void> deleteDependency(@PathVariable Long id){service.deleteDependency(id);return ApiResponse.ok(null);}
 @PostMapping("/artifacts") public ApiResponse<ExperimentArtifact> artifact(@RequestBody ExperimentArtifact a){return ApiResponse.ok(service.addArtifact(a));}
 @DeleteMapping("/artifacts/{id}") public ApiResponse<Void> deleteArtifact(@PathVariable Long id){service.deleteArtifact(id);return ApiResponse.ok(null);}
 @GetMapping("/tasks/{id}/artifacts") public ApiResponse<List<ExperimentArtifactView>> artifacts(@PathVariable Long id){return ApiResponse.ok(service.artifacts(id));}
}
