package co.yixiang.yshop.module.member.service.user;

import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.util.*;
import co.yixiang.yshop.module.member.controller.admin.user.vo.*;
import co.yixiang.yshop.module.member.dal.dataobject.user.MemberUserDO;
import co.yixiang.yshop.framework.common.pojo.PageResult;

import co.yixiang.yshop.module.member.convert.user.UserConvert;
import co.yixiang.yshop.module.member.dal.mysql.user.MemberUserMapper;

import static co.yixiang.yshop.framework.common.exception.util.ServiceExceptionUtil.exception;
import static co.yixiang.yshop.module.member.enums.ErrorCodeConstants.*;

/**
 * 用户 Service 实现类
 *
 * @author yshop
 */
@Service
@Validated
public class UserServiceImpl implements UserService {

    @Resource
    private MemberUserMapper userMapper;

    @Override
    @org.springframework.transaction.annotation.Transactional(rollbackFor = Exception.class)
    public Long createUser(UserCreateReqVO createReqVO) {
        // 插入
        MemberUserDO user = UserConvert.INSTANCE.convert(createReqVO);
        if (user.getLevelId() != null || user.getIntegral() != null && user.getIntegral().signum() != 0 || createReqVO.getGiftRemain() != null && createReqVO.getGiftRemain().signum() != 0) {
            throw new co.yixiang.yshop.framework.common.exception.ServiceException(409, "请先建会员资料，再通过开通或赠送操作授予等级、积分及额度");
        }
        user.setIntegral(BigDecimal.ZERO);
        user.setMemberCode(null);
        if (user.getStatus() == null) user.setStatus(co.yixiang.yshop.framework.common.enums.CommonStatusEnum.ENABLE.getStatus());
        if (cn.hutool.core.util.StrUtil.isBlank(user.getMobile())) user.setMobile(null);
        userMapper.insert(user);
        if (userMapper.updateById(new MemberUserDO().setId(user.getId()).setMemberCode("M" + String.format("%010d", user.getId()))) != 1) {
            throw new co.yixiang.yshop.framework.common.exception.ServiceException(409, "会员码生成失败，本次资料创建未完成");
        }
        // 返回
        return user.getId();
    }

    @Override
    public void updateUser(UserUpdateReqVO updateReqVO) {
        // 校验存在
        validateUserExists(updateReqVO.getId());
        // 更新
        MemberUserDO updateObj = UserConvert.INSTANCE.convert(updateReqVO);
        MemberUserDO current = userMapper.selectById(updateReqVO.getId());
        if (updateObj.getLevelId() != null && !Objects.equals(updateObj.getLevelId(), current.getLevelId())
                || updateObj.getMemberCode() != null && !Objects.equals(updateObj.getMemberCode(), current.getMemberCode())
                || updateObj.getIntegral() != null && updateObj.getIntegral().compareTo(current.getIntegral() == null ? BigDecimal.ZERO : current.getIntegral()) != 0
                || updateReqVO.getGiftRemain() != null && updateReqVO.getGiftRemain().signum() != 0) {
            throw new co.yixiang.yshop.framework.common.exception.ServiceException(409, "等级、积分及额度请通过专用操作修改");
        }
        updateObj.setLevelId(null); updateObj.setIntegral(null); updateObj.setMemberCode(null);
        if (cn.hutool.core.util.StrUtil.isBlank(updateObj.getMobile())) updateObj.setMobile(null);
        userMapper.updateById(updateObj);
    }

    /**
     * 更新金额与积分
     *
     * @param updateReqVO 更新信息
     */
    @Override
    public void updateMony(UserUpdateMoneyReqVO updateReqVO){
        throw new co.yixiang.yshop.framework.common.exception.ServiceException(409, "旧余额及积分调整入口已关闭，请使用会员经营专用操作");
    }


    @Override
    public void deleteUser(Long id) {
        // 校验存在
        validateUserExists(id);
        // 删除
        userMapper.deleteById(id);
    }

    private void validateUserExists(Long id) {
        if (userMapper.selectById(id) == null) {
            throw exception(USER_NOT_EXISTS);
        }
    }

    @Override
    public MemberUserDO getUser(Long id) {
        return userMapper.selectById(id);
    }

    @Override
    public List<MemberUserDO> getUserList(Collection<Long> ids) {
        return userMapper.selectBatchIds(ids);
    }

    @Override
    public PageResult<MemberUserDO> getUserPage(UserPageReqVO pageReqVO) {
        return userMapper.selectPage(pageReqVO);
    }

    @Override
    public List<MemberUserDO> getUserList(UserExportReqVO exportReqVO) {
        return userMapper.selectList(exportReqVO);
    }

}
