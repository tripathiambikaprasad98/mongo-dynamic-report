// Use: mongosh --eval "load('src/main/resources/samples/seed_reports.js')" 
db = db.getSiblingDB('reportdb');
db.reports.deleteMany({});
db.reports.insertOne(
{
  "reportName": "activeUsers",
  "collection": "users",
  "params": {
    "startDate": {
      "type": "date",
      "required": true,
      "default": "now-30d"
    },
    "endDate": {
      "type": "date",
      "required": true,
      "default": "{{startDate}}+30d"
    },
    "minLogins": {
      "type": "int",
      "default": 5,
      "min": 0
    },
    "status": {
      "type": "string",
      "required": false,
      "allowedValues": [
        "active",
        "inactive",
        "blocked"
      ]
    },
    "userId": {
      "type": "objectId",
      "required": false
    }
  },
  "pipeline": [
    {
      "$match": {
        "status": "{{string:status}}"
      }
    },
    {
      "$match": {
        "lastLogin": {
          "$gte": "{{date:startDate}}",
          "$lte": "{{date:endDate}}"
        },
        "loginCount": {
          "$gte": "{{int:minLogins}}"
        }
      }
    },
    {
      "$lookup": {
        "from": "orders",
        "let": {
          "uid": "{{objectId:userId}}"
        },
        "pipeline": [
          {
            "$match": {
              "$expr": {
                "$eq": [
                  "$userId",
                  "$$uid"
                ]
              }
            }
          }
        ],
        "as": "userOrders"
      }
    },
    {
      "$project": {
        "_id": 1,
        "name": 1,
        "ordersCount": {
          "$size": "$userOrders"
        }
      }
    }
  ]
}
);
print('Seeded sample report definition into reportdb.reports');
