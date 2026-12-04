package co.yixiang.yshop.module.system.framework.operatelog.core;

import com.mzt.logapi.service.IParseFunction;
import org.springframework.stereotype.Component;

@Component
public class MaskedContactParseFunction implements IParseFunction {
    public static final String NAME = "maskedContact";
    @Override public String functionName() { return NAME; }
    @Override public boolean executeBefore() { return false; }
    @Override public String apply(Object value) {
        if (value == null || value.toString().isBlank()) return "";
        String mobile = value.toString();
        int at = mobile.indexOf('@');
        if (at >= 0) return (at > 0 ? mobile.substring(0,1) : "") + "***" + mobile.substring(at);
        return mobile.length() >= 7 ? mobile.substring(0,3) + "****" + mobile.substring(mobile.length()-4) : "***";
    }
}
