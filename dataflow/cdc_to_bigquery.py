"""
Dataflow pipeline to stream CDC events from Pub/Sub to BigQuery.
This pipeline processes Debezium CDC events and loads them into BigQuery tables.
"""

import apache_beam as beam
from apache_beam.options.pipeline_options import PipelineOptions, StandardOptions
from apache_beam.io.gcp.bigquery import WriteToBigQuery, BigQueryDisposition
import json
import logging


class ParseCDCEvent(beam.DoFn):
    """Parse Debezium CDC event and extract relevant fields."""
    
    def process(self, element):
        try:
            event = json.loads(element.decode('utf-8'))
            
            # Extract table name from Debezium event
            source = event.get('source', {})
            table_name = source.get('table', '')
            
            # Get operation type (c=create, u=update, d=delete)
            op = event.get('op', '')
            
            # Get the actual data
            payload = event.get('after', {}) if op in ['c', 'u'] else event.get('before', {})
            
            if not payload:
                logging.warning(f"Empty payload for operation {op}")
                return
            
            # Add CDC metadata
            payload['_cdc_operation'] = op
            payload['_cdc_timestamp'] = event.get('ts_ms', 0) / 1000  # Convert to seconds
            payload['_cdc_source_table'] = table_name
            
            yield (table_name, payload)
            
        except Exception as e:
            logging.error(f"Error parsing CDC event: {e}")


class RouteToTable(beam.DoFn):
    """Route events to appropriate BigQuery tables based on source table."""
    
    TABLE_MAPPING = {
        'payments': 'raw_dev.cdc_payments',
        'inventory': 'raw_dev.cdc_inventory',
        'inventory_reservations': 'raw_dev.cdc_inventory_reservations',
        'orders': 'raw_dev.cdc_orders',
        'shipments': 'raw_dev.cdc_shipments',
    }
    
    def process(self, element):
        table_name, payload = element
        bq_table = self.TABLE_MAPPING.get(table_name)
        
        if bq_table:
            yield beam.pvalue.TaggedOutput(table_name, payload)
        else:
            logging.warning(f"Unknown table: {table_name}")


def run_pipeline(argv=None):
    """Run the CDC streaming pipeline."""
    
    pipeline_options = PipelineOptions(argv)
    pipeline_options.view_as(StandardOptions).streaming = True
    
    with beam.Pipeline(options=pipeline_options) as p:
        
        # Read from Pub/Sub
        cdc_events = (
            p
            | 'Read from Pub/Sub' >> beam.io.ReadFromPubSub(
                topic='projects/order-analytics-platform/topics/cdc-events'
            )
            | 'Parse CDC Events' >> beam.ParDo(ParseCDCEvent())
        )
        
        # Route to appropriate tables
        routed_events = cdc_events | 'Route to Tables' >> beam.ParDo(RouteToTable()).with_outputs(
            'payments',
            'inventory',
            'inventory_reservations',
            'orders',
            'shipments'
        )
        
        # Write payments to BigQuery
        _ = (
            routed_events.payments
            | 'Write Payments to BigQuery' >> WriteToBigQuery(
                table='order-analytics-platform:raw_dev.cdc_payments',
                schema='SCHEMA_AUTODETECT',
                write_disposition=BigQueryDisposition.WRITE_APPEND,
                create_disposition=BigQueryDisposition.CREATE_IF_NEEDED
            )
        )
        
        # Write inventory to BigQuery
        _ = (
            routed_events.inventory
            | 'Write Inventory to BigQuery' >> WriteToBigQuery(
                table='order-analytics-platform:raw_dev.cdc_inventory',
                schema='SCHEMA_AUTODETECT',
                write_disposition=BigQueryDisposition.WRITE_APPEND,
                create_disposition=BigQueryDisposition.CREATE_IF_NEEDED
            )
        )
        
        # Write reservations to BigQuery
        _ = (
            routed_events.inventory_reservations
            | 'Write Reservations to BigQuery' >> WriteToBigQuery(
                table='order-analytics-platform:raw_dev.cdc_inventory_reservations',
                schema='SCHEMA_AUTODETECT',
                write_disposition=BigQueryDisposition.WRITE_APPEND,
                create_disposition=BigQueryDisposition.CREATE_IF_NEEDED
            )
        )
        
        # Write orders to BigQuery
        _ = (
            routed_events.orders
            | 'Write Orders to BigQuery' >> WriteToBigQuery(
                table='order-analytics-platform:raw_dev.cdc_orders',
                schema='SCHEMA_AUTODETECT',
                write_disposition=BigQueryDisposition.WRITE_APPEND,
                create_disposition=BigQueryDisposition.CREATE_IF_NEEDED
            )
        )
        
        # Write shipments to BigQuery
        _ = (
            routed_events.shipments
            | 'Write Shipments to BigQuery' >> WriteToBigQuery(
                table='order-analytics-platform:raw_dev.cdc_shipments',
                schema='SCHEMA_AUTODETECT',
                write_disposition=BigQueryDisposition.WRITE_APPEND,
                create_disposition=BigQueryDisposition.CREATE_IF_NEEDED
            )
        )


if __name__ == '__main__':
    logging.getLogger().setLevel(logging.INFO)
    run_pipeline()
