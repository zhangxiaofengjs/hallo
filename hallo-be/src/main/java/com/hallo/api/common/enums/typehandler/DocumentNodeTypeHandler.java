package com.hallo.api.common.enums.typehandler;

import com.hallo.api.common.enums.DocumentNodeType;
import com.hallo.fw.typehandler.AbstractIntegerEnumTypeHandler;

public class DocumentNodeTypeHandler extends AbstractIntegerEnumTypeHandler<DocumentNodeType> {

  @Override
  protected Integer getValue(DocumentNodeType enumValue) {
    return enumValue.getValue();
  }

  @Override
  protected DocumentNodeType fromValue(Integer value) {
    return DocumentNodeType.fromValue(value);
  }
}
