package com.meteorite.meteosuikit.api.render;

import net.minecraft.resources.ResourceLocation;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.ToIntFunction;

/**
 * 图标图集切片：把规则网格贴图按行列切成 {@link UiIcon.Sprite}，供图标条等控件使用。
 *
 * <p>行自上而下、列自左而右。默认网格占满整张贴图，切片重载可指定网格原点与贴图真实宽高。</p>
 */
public record UiIconSheet(ResourceLocation texture, int cellWidth, int cellHeight, int columns, int rows) {

    public UiIconSheet {
        Objects.requireNonNull(texture, "Sheet texture");
        if (cellWidth <= 0 || cellHeight <= 0) throw new IllegalArgumentException("Invalid cell size");
        if (columns <= 0 || rows <= 0) throw new IllegalArgumentException("Invalid sheet extent");
    }

    /** 切出第 {@code row} 行、第 {@code column} 列（均从 0 起）的图标；宽高等于单元格尺寸。 */
    public UiIcon cell(int row, int column) {
        return cellInRegion(row, column, 0, 0, columns * cellWidth, rows * cellHeight);
    }

    /** 按零起始行列切片，原点为网格左上角，宽高为整张贴图的像素尺寸。 */
    public UiIcon cell(int row, int column, int originU, int originV, int sheetWidth, int sheetHeight) {
        requireRegion(originU, originV, sheetWidth, sheetHeight);
        return cellInRegion(row, column, originU, originV, sheetWidth, sheetHeight);
    }

    /** 按提取器提供的零起始行列切片，返回按枚举声明顺序迭代的不可修改映射。 */
    public <E extends Enum<E>> Map<E, UiIcon> registry(Class<E> enumType,
            ToIntFunction<? super E> row, ToIntFunction<? super E> column) {
        return registryInRegion(enumType, row, column, 0, 0, columns * cellWidth, rows * cellHeight);
    }

    /** 从指定原点和贴图尺寸的子图集生成不可修改的枚举图标映射。 */
    public <E extends Enum<E>> Map<E, UiIcon> registry(Class<E> enumType,
            ToIntFunction<? super E> row, ToIntFunction<? super E> column,
            int originU, int originV, int sheetWidth, int sheetHeight) {
        requireRegion(originU, originV, sheetWidth, sheetHeight);
        return registryInRegion(enumType, row, column, originU, originV, sheetWidth, sheetHeight);
    }

    private void requireRegion(int originU, int originV, int sheetWidth, int sheetHeight) {
        if (originU < 0 || originV < 0 || originU + (long) columns * cellWidth > sheetWidth
                || originV + (long) rows * cellHeight > sheetHeight) {
            throw new IllegalArgumentException("Invalid sheet region");
        }
    }

    private UiIcon cellInRegion(int row, int column, int originU, int originV, int sheetWidth, int sheetHeight) {
        if (row < 0 || row >= rows || column < 0 || column >= columns) {
            throw new IllegalArgumentException("Sheet cell out of range");
        }
        return new UiIcon.Sprite(texture, originU + column * cellWidth, originV + row * cellHeight,
                cellWidth, cellHeight, sheetWidth, sheetHeight);
    }

    private <E extends Enum<E>> Map<E, UiIcon> registryInRegion(Class<E> enumType,
            ToIntFunction<? super E> row, ToIntFunction<? super E> column,
            int originU, int originV, int sheetWidth, int sheetHeight) {
        Objects.requireNonNull(row, "row");
        Objects.requireNonNull(column, "column");
        EnumMap<E, UiIcon> icons = new EnumMap<>(enumType);
        for (E key : enumType.getEnumConstants()) {
            icons.put(key, cellInRegion(row.applyAsInt(key), column.applyAsInt(key),
                    originU, originV, sheetWidth, sheetHeight));
        }
        return Collections.unmodifiableMap(icons);
    }
}
