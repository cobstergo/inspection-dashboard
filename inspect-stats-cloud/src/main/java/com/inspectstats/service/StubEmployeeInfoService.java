package com.inspectstats.service;

import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * {@link EmployeeInfoService} 的**占位实现**（预留）。
 *
 * <p>链路已接通，但数据源尚未接入，因此永远返回空：按工号查不到员工，也拉不到部门数据。
 * 效果是 —— 看板的「提交人姓名」回退为工号、「部门」一列为空，
 * 其余统计不受影响，且**不会报错**。</p>
 *
 * <p><b>接入真实数据源时</b>：新增一个 {@code EmployeeInfoService} 实现并标注
 * {@code @Service @Primary}，或直接删掉本类，{@link EmployeeSyncService} 无需改动。</p>
 */
@Service
public class StubEmployeeInfoService implements EmployeeInfoService {

    private static final Logger log = LoggerFactory.getLogger(StubEmployeeInfoService.class);

    /** 只在首次调用时提示一次，避免每次上报都刷日志 */
    private volatile boolean warned = false;

    /**
     * {@inheritDoc}
     *
     * <p>占位实现：数据源尚未接入，因此恒返回空，并且只在首次调用时提示一次日志。</p>
     *
     * @param empNo 工号；本实现不读取该值，仅为保持接口语义
     * @return 恒为 {@link Optional#empty()}
     */
    @Override
    public Optional<EmployeeInfo> findByEmpNo(String empNo) {
        warnOnce();
        return Optional.empty();
    }

    /**
     * {@inheritDoc}
     *
     * <p>占位实现：数据源尚未接入，因此恒返回空列表；调用方
     * （{@link EmployeeSyncService#refreshDepartments()}）据此保持
     * {@code department} 表不变，而不是清空它。</p>
     *
     * @return 恒为空列表
     */
    @Override
    public List<DepartmentInfo> fetchDepartments() {
        warnOnce();
        return List.of();
    }

    private void warnOnce() {
        if (!warned) {
            warned = true;
            log.info("EmployeeInfoService has no real data source wired up yet "
                    + "(running the stub implementation): employee names and departments will not be "
                    + "filled in, so the dashboard falls back to employee numbers and leaves the "
                    + "department columns empty. Provide an EmployeeInfoService implementation "
                    + "annotated with @Primary to enable it.");
        }
    }
}
