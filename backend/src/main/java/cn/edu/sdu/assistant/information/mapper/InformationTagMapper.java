package cn.edu.sdu.assistant.information.mapper;

import cn.edu.sdu.assistant.information.dto.InformationTagView;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

public interface InformationTagMapper {

    @Insert("INSERT IGNORE INTO information_tag(information_id, tag_id) VALUES(#{informationId}, #{tagId})")
    int link(@Param("informationId") Long informationId, @Param("tagId") Long tagId);

    @Delete("DELETE FROM information_tag WHERE information_id = #{informationId} AND tag_id = #{tagId}")
    int unlink(@Param("informationId") Long informationId, @Param("tagId") Long tagId);

    @Select("<script>SELECT it.information_id AS informationId, t.name AS name FROM information_tag it " +
            "JOIN tag t ON t.id = it.tag_id WHERE it.information_id IN " +
            "<foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach></script>")
    List<InformationTagView> namesByInformationIds(@Param("ids") List<Long> ids);
}
