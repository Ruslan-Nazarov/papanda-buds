const {test}=require('node:test');const assert=require('node:assert/strict');const {summary,sinceDays}=require('../analytics.cjs');
test('empty is unknown, not zero volume',()=>assert.equal(summary([]).mean,null));
test('time weighted distribution and percentiles',()=>{let r=summary([{volume:3,max_volume:10,seconds:90},{volume:9,max_volume:10,seconds:10}]);assert.equal(r.mean,36);assert.equal(r.median,30);assert.equal(r.p90,30);assert.equal(r.p95,90);assert.deepEqual(r.bins,[90,0,0,10]);});
test('different device volume scales',()=>assert.equal(summary([{volume:3,max_volume:6,seconds:10},{volume:10,max_volume:20,seconds:30}]).mean,50));
test('boundary bin 80 percent',()=>assert.deepEqual(summary([{volume:8,max_volume:10,seconds:5}]).bins,[0,0,0,5]));
test('calendar day boundaries',()=>assert.equal(sinceDays(2,new Date(2026,11,10,11)),new Date(2026,11,9).getTime()));
