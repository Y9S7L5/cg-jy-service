package com.cg.jy.controller;

import com.cg.jy.config.SmartCareDataSource;
import org.bson.types.ObjectId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

/**
 * 患者信息补全接口（检验视图诊断展示用）。
 *
 * 宿主 postMessage 的患者负载可能缺 diagnosisHistoryList / status / 出科时间，
 * 前端通过本接口从 SmartCare.patient 拉取完整文档后再解析诊断。
 * 查询标识兼容：_id（ObjectId 或字符串）、pid、hisPid；mrn 走 by-mrn。
 */
@RestController
@RequestMapping("/api/patient")
public class PatientController {

    private static final Logger logger = LoggerFactory.getLogger(PatientController.class);

    /** 诊断解析所需字段（其余大字段不返回，减小传输体积） */
    private static final String[] INCLUDE_FIELDS = {
            "diagnosisHistoryList", "status", "icuDischargeTime", "dischargeTime", "outTime"
    };

    private final MongoTemplate smartCareMongo;

    @Autowired
    public PatientController(SmartCareDataSource smartCareDataSource) {
        this.smartCareMongo = smartCareDataSource.template();
    }

    /**
     * 按 id 查询患者（兼容 _id / pid / hisPid）
     */
    @GetMapping
    public Map<String, Object> getById(@RequestParam String id) {
        Criteria criteria;
        if (ObjectId.isValid(id)) {
            criteria = new Criteria().orOperator(
                    Criteria.where("_id").is(new ObjectId(id)),
                    Criteria.where("_id").is(id),
                    Criteria.where("pid").is(id),
                    Criteria.where("hisPid").is(id));
        } else {
            criteria = new Criteria().orOperator(
                    Criteria.where("_id").is(id),
                    Criteria.where("pid").is(id),
                    Criteria.where("hisPid").is(id));
        }
        return findOne(new Query(criteria));
    }

    /**
     * 按住院号 mrn 查询患者
     */
    @GetMapping("/by-mrn")
    public Map<String, Object> getByMrn(@RequestParam String mrn) {
        return findOne(new Query(Criteria.where("mrn").is(mrn)));
    }

    private Map<String, Object> findOne(Query query) {
        Map<String, Object> result = new HashMap<>();
        try {
            query.fields().include(INCLUDE_FIELDS);
            Map patient = smartCareMongo.findOne(query, Map.class, "patient");
            if (patient == null) {
                result.put("code", 404);
                result.put("message", "患者不存在");
                result.put("data", null);
                return result;
            }
            result.put("code", 200);
            result.put("message", "success");
            result.put("data", patient);
        } catch (Exception e) {
            logger.error("查询患者失败", e);
            result.put("code", 500);
            result.put("message", "查询失败: " + e.getMessage());
            result.put("data", null);
        }
        return result;
    }
}
