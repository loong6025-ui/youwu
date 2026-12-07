package com.example.youwu.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.youwu.entity.Comment;
import com.example.youwu.vo.CommentVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface CommentMapper extends BaseMapper<Comment> {

    List<CommentVO> selectByPostId(@Param("postId") Long postId,
                                   @Param("offset") int offset,
                                   @Param("size") int size);
}
