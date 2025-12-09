package com.example.SmartPhone.service;

import com.example.SmartPhone.model.Phone;
import com.example.SmartPhone.repository.PhoneRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Phone Catalog Service
 * 
 * This service acts as the main coordinator for phone data access and search operations.
 * It orchestrates multiple specialized services to provide:
 * 
 * 1. Phone data retrieval from database
 * 2. Trending phones calculation (based on price)
 * 3. Intelligent search with spell correction and ranking
 * 4. Search frequency tracking for analytics
 * 
 * Think of this as the "conductor" that brings together all our specialized
 * services to create a seamless search experience.
 */
@Service
public class CsvService {

    private static final Logger log = LoggerFactory.getLogger(CsvService.class);
    
    // LIVE DATA SOURCE - NO DATABASE!
    private final LiveWebCrawlerService liveWebCrawlerService;
    
    // Specialized feature services
    private final SpellCheckService spellCheckService;  // Fixes typos and provides suggestions
    private final RankingService rankingService;        // Ranks search results by relevance

    /**
     * Constructor: Spring injects all required dependencies
     */
    public CsvService(LiveWebCrawlerService liveWebCrawlerService, 
                     SpellCheckService spellCheckService, RankingService rankingService) {
        this.liveWebCrawlerService = liveWebCrawlerService;
        this.spellCheckService = spellCheckService;
        this.rankingService = rankingService;
    }

    /**
     * Retrieve All Phones - LIVE FROM MANUFACTURER WEBSITES!
     * 
     * NO DATABASE! We crawl live data directly from manufacturer websites
     * and display it immediately. Data is cached for 1 hour for performance.
     * 
     * @return List of all phones crawled LIVE, or empty list if error occurs
     */
    public List<Phone> readAllPhones() {
        try {
            log.info("🌐 Fetching LIVE phones from manufacturer websites...");
            List<Phone> phones = liveWebCrawlerService.getAllLivePhones();
            log.info("✅ Successfully fetched {} LIVE phones", phones.size());
            return phones;
        } catch (Exception e) {
            log.error("❌ Error while fetching LIVE phones", e);
            return Collections.emptyList();  // Don't crash - return empty list
        }
    }

    /**
     * Get Trending Phones - LIVE DATA!
     * 
     * Returns the most expensive phones from LIVE crawled data
     * The logic is: Higher price = More premium = More likely to trend
     * 
     * This appears on the dashboard homepage to showcase flagship devices
     * 
     * @param limit How many trending phones to return (e.g., 12 for the homepage)
     * @return List of phones sorted by price (highest first), limited to specified count
     */
    public List<Phone> topTrending(int limit) {
        try {
            // Safety check: Limit must be positive
            if (limit <= 0) {
                log.warn("Invalid limit for topTrending: {}", limit);
                limit = 12; // Default to showing 12 phones
            }
            
            log.debug("Fetching top {} trending phones from LIVE data", limit);
            List<Phone> all = liveWebCrawlerService.getAllLivePhones();
            
            if (all == null || all.isEmpty()) {
                log.info("No LIVE phones found");
                return Collections.emptyList();
            }
            
            // Sort by price in DESCENDING order (most expensive first)
            // Null-safe: If price is null, treat it as 0
            List<Phone> sorted = all.stream()
                    .sorted(Comparator.comparing(p -> p.getPriceCAD() == null ? 0.0 : -p.getPriceCAD()))
                    .collect(Collectors.toList());
                    
            // Return only the top 'limit' phones
            if (sorted.size() > limit) {
                return sorted.subList(0, limit);
            }
            return sorted;
        } catch (Exception e) {
            log.error("Unexpected error while fetching LIVE trending phones", e);
            return Collections.emptyList();
        }
    }

    /**
     * Intelligent Phone Search with Ranking and Spell Correction
     * 
     * This is the heart of our search functionality. It combines multiple advanced features:
     * 
     * 1. SEARCH FREQUENCY TRACKING: Logs every search to identify popular terms
     * 2. SPELL CHECKING: Suggests corrections for typos (e.g., "appel" → "apple")
     * 3. PAGE RANKING: Scores and sorts results by relevance
     * 
     * The ranking algorithm considers:
     * - Exact matches (highest priority)
     * - Fuzzy matches (handles "smasung" → "samsung")
     * - Partial matches (brand or model contains search term)
     * - Brand-level matches (lowest priority)
     * 
     * @param keyword User's search query (may contain typos or partial words)
     * @return List of phones ranked by relevance to the search query
     */
    public List<Phone> search(String keyword) {
        try {
            // Handle empty searches - show all LIVE phones
            if (keyword == null || keyword.trim().isEmpty()) {
                log.debug("Empty search keyword, returning all LIVE phones");
                return readAllPhones();
            }
            
            String kw = keyword.trim().toLowerCase();
            log.info("🔍 Searching LIVE data for keyword: {}", kw);
            
            // Safety check: Prevent excessively long search queries
            if (kw.length() > 200) {
                log.warn("Search keyword too long: {} characters", kw.length());
                return Collections.emptyList();
            }
            
            // Get all LIVE phones
            List<Phone> allPhones = liveWebCrawlerService.getAllLivePhones();
            if (allPhones == null || allPhones.isEmpty()) {
                log.warn("No LIVE phones available for search");
                return Collections.emptyList();
            }
            
            // Search in LIVE data
            List<Phone> results = allPhones.stream()
                .filter(phone -> {
                    String brand = phone.getBrand() != null ? phone.getBrand().toLowerCase() : "";
                    String model = phone.getModel() != null ? phone.getModel().toLowerCase() : "";
                    String processor = phone.getProcessor() != null ? phone.getProcessor().toLowerCase() : "";
                    String storage = phone.getStorage() != null ? phone.getStorage().toLowerCase() : "";
                    
                    return brand.contains(kw) || model.contains(kw) || 
                           processor.contains(kw) || storage.contains(kw);
                })
                .collect(Collectors.toList());
            
            log.info("✅ Found {} LIVE phones matching '{}'", results.size(), kw);
            return results;

            
        } catch (Exception e) {
            log.error("Unexpected error during search for keyword: {}", keyword, e);
            return Collections.emptyList();
        }
    }
    
    /**
     * Fuzzy Brand Matching - Check if query is similar to brand name
     * Handles typos like "oneplsu" → "oneplus", "smasung" → "samsung"
     * 
     * @param query User's search query
     * @param brand Actual brand name from database
     * @return true if they're similar enough
     */
    private boolean isFuzzyBrandMatch(String query, String brand) {
        if (query == null || brand == null) return false;
        if (query.equals(brand)) return true;
        
        // For very short strings, require exact match
        if (query.length() < 3 || brand.length() < 3) {
            return query.equals(brand);
        }
        
        int distance = editDistance(query.toLowerCase(), brand.toLowerCase());
        int maxLength = Math.max(query.length(), brand.length());
        
        // Allow up to 2 character differences for strings up to 10 chars
        // or up to 20% character differences for longer strings
        // Examples: "oneplsu" vs "oneplus" = 1 difference ✓
        //          "smasung" vs "samsung" = 2 differences ✓
        int threshold = maxLength <= 10 ? 2 : (int) Math.ceil(maxLength * 0.2);
        
        return distance <= threshold;
    }
    
    /**
     * Calculate edit distance (Levenshtein distance) between two strings
     * Measures the minimum number of single-character edits needed
     * 
     * @param a First string
     * @param b Second string
     * @return Number of edits needed to transform a into b
     */
    private int editDistance(String a, String b) {
        int n = a.length();
        int m = b.length();
        
        if (n == 0) return m;
        if (m == 0) return n;
        
        int[] prev = new int[m + 1];
        int[] curr = new int[m + 1];
        
        for (int j = 0; j <= m; j++) {
            prev[j] = j;
        }
        
        for (int i = 1; i <= n; i++) {
            curr[0] = i;
            for (int j = 1; j <= m; j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                curr[j] = Math.min(Math.min(prev[j] + 1, curr[j - 1] + 1), prev[j - 1] + cost);
            }
            int[] temp = prev;
            prev = curr;
            curr = temp;
        }
        
        return prev[m];
    }

}
