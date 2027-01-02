package com.allergyllm.platform.rag.query;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.allergyllm.platform.allergen.Allergen;
import com.allergyllm.platform.knowledge.Drug;
import com.allergyllm.platform.knowledge.DrugAlias;
import com.allergyllm.platform.knowledge.Ingredient;
import com.allergyllm.platform.kg.DrugCategory;
import com.allergyllm.platform.mapper.AllergenAliasMapper;
import com.allergyllm.platform.mapper.AllergenMapper;
import com.allergyllm.platform.mapper.DrugAliasMapper;
import com.allergyllm.platform.mapper.DrugCategoryMapper;
import com.allergyllm.platform.mapper.DrugMapper;
import com.allergyllm.platform.mapper.IngredientAliasMapper;
import com.allergyllm.platform.mapper.IngredientMapper;
import com.allergyllm.platform.rag.AllergenAlias;
import com.allergyllm.platform.rag.IngredientAlias;
import com.allergyllm.platform.rag.support.TextNormalizer;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 药品/成分/过敏原/类别的名称与别名词典。只读取启用数据，用于查询实体识别与精确匹配加权。
 */
@Component
public class KnowledgeDictionary {

    private final DrugMapper drugMapper;
    private final DrugAliasMapper drugAliasMapper;
    private final IngredientMapper ingredientMapper;
    private final IngredientAliasMapper ingredientAliasMapper;
    private final AllergenMapper allergenMapper;
    private final AllergenAliasMapper allergenAliasMapper;
    private final DrugCategoryMapper categoryMapper;

    private final AtomicReference<Snapshot> snapshot = new AtomicReference<>();
    private final Object lock = new Object();

    public KnowledgeDictionary(DrugMapper drugMapper, DrugAliasMapper drugAliasMapper,
                               IngredientMapper ingredientMapper, IngredientAliasMapper ingredientAliasMapper,
                               AllergenMapper allergenMapper, AllergenAliasMapper allergenAliasMapper,
                               DrugCategoryMapper categoryMapper) {
        this.drugMapper = drugMapper;
        this.drugAliasMapper = drugAliasMapper;
        this.ingredientMapper = ingredientMapper;
        this.ingredientAliasMapper = ingredientAliasMapper;
        this.allergenMapper = allergenMapper;
        this.allergenAliasMapper = allergenAliasMapper;
        this.categoryMapper = categoryMapper;
    }

    public List<DictTerm> terms() {
        return snapshot().terms();
    }

    public Drug drug(Long id) {
        return snapshot().drugs().get(id);
    }

    public Ingredient ingredient(Long id) {
        return snapshot().ingredients().get(id);
    }

    public Allergen allergen(Long id) {
        return snapshot().allergens().get(id);
    }

    public void refresh() {
        synchronized (lock) {
            snapshot.set(null);
        }
    }

    public int size() {
        return snapshot().terms().size();
    }

    private Snapshot snapshot() {
        Snapshot current = snapshot.get();
        if (current != null) {
            return current;
        }
        synchronized (lock) {
            if (snapshot.get() == null) {
                snapshot.set(load());
            }
            return snapshot.get();
        }
    }

    private Snapshot load() {
        List<Drug> drugs = drugMapper.selectList(Wrappers.<Drug>lambdaQuery()
                .eq(Drug::getDrugStatus, 1)
                .orderByAsc(Drug::getDrugId));
        List<Ingredient> ingredients = ingredientMapper.selectList(Wrappers.<Ingredient>lambdaQuery()
                .eq(Ingredient::getRecordStatus, 1)
                .orderByAsc(Ingredient::getIngredientId));
        List<Allergen> allergens = allergenMapper.selectList(Wrappers.<Allergen>lambdaQuery()
                .eq(Allergen::getRecordStatus, 1)
                .orderByAsc(Allergen::getAllergenId));
        List<DrugCategory> categories = categoryMapper.selectList(Wrappers.<DrugCategory>lambdaQuery()
                .eq(DrugCategory::getRecordStatus, 1)
                .orderByAsc(DrugCategory::getCategoryId));

        Map<Long, List<String>> drugAliases = group(drugAliasMapper.selectList(
                        Wrappers.<DrugAlias>lambdaQuery().orderByAsc(DrugAlias::getDrugAliasId)),
                DrugAlias::getDrugId, DrugAlias::getAliasName);
        Map<Long, List<String>> ingredientAliases = group(ingredientAliasMapper.selectList(
                        Wrappers.<IngredientAlias>lambdaQuery().orderByAsc(IngredientAlias::getIngredientAliasId)),
                IngredientAlias::getIngredientId, IngredientAlias::getAliasName);
        Map<Long, List<String>> allergenAliases = group(allergenAliasMapper.selectList(
                        Wrappers.<AllergenAlias>lambdaQuery().orderByAsc(AllergenAlias::getAliasId)),
                AllergenAlias::getAllergenId, AllergenAlias::getAliasName);

        Map<String, DictTerm> unique = new LinkedHashMap<>();
        for (Drug drug : drugs) {
            add(unique, "DRUG", drug.getDrugId(), drug.getGenericName(), drug.getGenericName(), "GENERIC_NAME", 1.0);
            add(unique, "DRUG", drug.getDrugId(), drug.getBrandName(), drug.getGenericName(), "BRAND_NAME", 0.98);
            add(unique, "DRUG", drug.getDrugId(), drug.getFullName(), drug.getGenericName(), "FULL_NAME", 0.96);
            add(unique, "DRUG", drug.getDrugId(), drug.getEnglishName(), drug.getGenericName(), "ENGLISH_NAME", 0.92);
            for (String alias : drugAliases.getOrDefault(drug.getDrugId(), List.of())) {
                add(unique, "DRUG", drug.getDrugId(), alias, drug.getGenericName(), "ALIAS", 0.94);
            }
        }
        for (Ingredient ingredient : ingredients) {
            add(unique, "INGREDIENT", ingredient.getIngredientId(), ingredient.getStandardName(),
                    ingredient.getStandardName(), "GENERIC_NAME", 1.0);
            add(unique, "INGREDIENT", ingredient.getIngredientId(), ingredient.getEnglishName(),
                    ingredient.getStandardName(), "ENGLISH_NAME", 0.92);
            for (String alias : ingredientAliases.getOrDefault(ingredient.getIngredientId(), List.of())) {
                add(unique, "INGREDIENT", ingredient.getIngredientId(), alias,
                        ingredient.getStandardName(), "ALIAS", 0.94);
            }
        }
        for (Allergen allergen : allergens) {
            add(unique, "ALLERGEN", allergen.getAllergenId(), allergen.getStandardName(),
                    allergen.getStandardName(), "GENERIC_NAME", 1.0);
            for (String alias : allergenAliases.getOrDefault(allergen.getAllergenId(), List.of())) {
                add(unique, "ALLERGEN", allergen.getAllergenId(), alias,
                        allergen.getStandardName(), "ALIAS", 0.94);
            }
        }
        for (DrugCategory category : categories) {
            add(unique, "CATEGORY", category.getCategoryId(), category.getCategoryName(),
                    category.getCategoryName(), "CATEGORY_NAME", 0.90);
        }

        List<DictTerm> terms = new ArrayList<>(unique.values());
        terms.sort(Comparator.comparingInt((DictTerm term) -> term.matchKey().length()).reversed());
        return new Snapshot(terms,
                drugs.stream().collect(Collectors.toMap(Drug::getDrugId, Function.identity(), (a, b) -> a)),
                ingredients.stream().collect(Collectors.toMap(Ingredient::getIngredientId,
                        Function.identity(), (a, b) -> a)),
                allergens.stream().collect(Collectors.toMap(Allergen::getAllergenId,
                        Function.identity(), (a, b) -> a)));
    }

    private void add(Map<String, DictTerm> unique, String type, Long id, String name,
                     String canonicalName, String kind, double confidence) {
        String key = TextNormalizer.matchKey(name);
        if (key.length() < 2) {
            return;
        }
        String uniqueKey = type + ":" + id + ":" + kind + ":" + key;
        unique.putIfAbsent(uniqueKey, new DictTerm(type, id, name, canonicalName, key, kind, confidence));
    }

    private <T> Map<Long, List<String>> group(List<T> rows, Function<T, Long> idGetter,
                                              Function<T, String> nameGetter) {
        Map<Long, List<String>> result = new HashMap<>();
        for (T row : rows) {
            String name = nameGetter.apply(row);
            if (name != null && !name.isBlank()) {
                result.computeIfAbsent(idGetter.apply(row), key -> new ArrayList<>()).add(name);
            }
        }
        return result;
    }

    public record DictTerm(String type, Long id, String name, String canonicalName,
                           String matchKey, String kind, double confidence) {
    }

    private record Snapshot(List<DictTerm> terms, Map<Long, Drug> drugs,
                            Map<Long, Ingredient> ingredients, Map<Long, Allergen> allergens) {
    }
}
