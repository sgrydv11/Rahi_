package com.hoopr.admin;
import java.util.*;
/** Administrative lists reveal identifiers for operations, not full email addresses. */
final class AdminPrivacy {
 static String email(String value){if(value==null||value.indexOf('@')<1||value.indexOf('@')==value.length()-1)return "Hidden";int at=value.indexOf('@');return value.substring(0,1)+"***@"+value.substring(at+1,at+2)+"***";}
 static Map<String,Object> record(Map<String,Object> row){var copy=new LinkedHashMap<String,Object>(row);copy.replaceAll((key,value)->key.toLowerCase(Locale.ROOT).contains("email")&&value instanceof String s?email(s):value);return copy;}
 static List<Map<String,Object>> records(List<Map<String,Object>> rows){return rows.stream().map(AdminPrivacy::record).toList();}
}
