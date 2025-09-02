package com.xiaoxin.youyu.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.IService;
import com.xiaoxin.youyu.model.domain.Team;
import com.xiaoxin.youyu.model.domain.User;
import com.xiaoxin.youyu.model.dto.TeamQuery;
import com.xiaoxin.youyu.model.request.TeamJoinRequest;
import com.xiaoxin.youyu.model.request.TeamQuitRequest;
import com.xiaoxin.youyu.model.request.TeamUpdateRequest;
import com.xiaoxin.youyu.model.vo.TeamUserVO;

import java.util.List;

/**
 * 队伍服务
 *
 * 
 */
public interface TeamService extends IService<Team> {

    /**
     * 创建队伍
     *
     * @param team
     * @param loginUser
     * @return
     */
    long addTeam(Team team, User loginUser);

    /**
     * 搜索队伍
     *
     * @param teamQuery
     * @param isAdmin
     * @return
     */
    List<TeamUserVO> listTeams(TeamQuery teamQuery, boolean isAdmin);

    /**
     * 更新队伍
     *
     * @param teamUpdateRequest
     * @param loginUser
     * @return
     */
    boolean updateTeam(TeamUpdateRequest teamUpdateRequest, User loginUser);

    /**
     * 加入队伍
     *
     * @param teamJoinRequest
     * @return
     */
    boolean joinTeam(TeamJoinRequest teamJoinRequest, User loginUser);

    /**
     * 退出队伍
     *
     * @param teamQuitRequest
     * @param loginUser
     * @return
     */
    boolean quitTeam(TeamQuitRequest teamQuitRequest, User loginUser);



    /**
     * 删除（解散）队伍
     *
     * @param id
     * @param loginUser
     * @return
     */
    boolean deleteTeam(long id, User loginUser);


    IPage<TeamUserVO> listTeamsByPage(IPage<Team> page, TeamQuery teamQuery, boolean isAdmin);
}
